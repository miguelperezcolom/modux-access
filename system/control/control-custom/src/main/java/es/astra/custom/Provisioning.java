package es.astra.custom;

import com.fasterxml.jackson.databind.*;
import java.net.*;
import java.net.http.*;
import java.time.Duration;
import java.util.*;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.scheduling.annotation.*;
import org.springframework.stereotype.Component;
import org.springframework.transaction.support.TransactionTemplate;

// Single worker. No database lock is held during remote calls.
// The durable work item stores the desired state, not an ordered list of stale requests.
@Component @EnableScheduling
class Provisioning {
    private static final String ROOT="http://127.0.0.1:18543";
    private static final String USERS="/admin/realms/astra/users";
    private final HttpClient client=HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(2)).build();
    private final ObjectMapper json=new ObjectMapper();
    private final JdbcTemplate db;
    private final TransactionTemplate tx;
    private final String secret;

    Provisioning(JdbcTemplate db, TransactionTemplate tx, @Value("${SYNC_SECRET}") String secret) {
        this.db=db;
        this.tx=tx;
        this.secret=secret;
    }

    record Job(long person,String email,String username,String subject,boolean active) {}
    static class RemoteFailure extends Exception {
        final int status;
        RemoteFailure(int status) { this.status=status; }
    }

    private JsonNode call(String method,String path,String token,Object payload) throws Exception {
        var request=HttpRequest.newBuilder(URI.create(ROOT+path)).timeout(Duration.ofSeconds(4));
        if (token==null) request.header("Content-Type","application/x-www-form-urlencoded");
        else request.header("Authorization","Bearer "+token).header("Content-Type","application/json");
        var body=payload==null?HttpRequest.BodyPublishers.noBody():HttpRequest.BodyPublishers.ofString(
            token==null?payload.toString():json.writeValueAsString(payload));
        var response=client.send(request.method(method,body).build(),HttpResponse.BodyHandlers.ofString());
        if (response.statusCode()/100!=2) throw new RemoteFailure(response.statusCode());
        return json.readTree(response.body());
    }

    private String token() throws Exception {
        return call("POST","/realms/astra/protocol/openid-connect/token",null,
            "grant_type=client_credentials&client_id=synchronizer&client_secret="+
            URLEncoder.encode(secret,java.nio.charset.StandardCharsets.UTF_8)).required("access_token").asText();
    }

    private String find(Job job,String token) throws Exception {
        var users=call("GET",USERS+"?exact=true&username="+job.username(),token,null);
        if (users.isEmpty()) return null;
        var user=users.get(0);
        if (!job.email().equalsIgnoreCase(user.path("email").asText()) ||
            !job.username().equals(user.path("username").asText())) throw new RemoteFailure(409);
        return user.required("id").asText();
    }

    private String apply(Job job) throws Exception {
        String token=token();
        String id=job.subject()==null?find(job,token):job.subject();
        if (job.active()) {
            if (id==null) {
                call("POST",USERS,token,Map.of("username",job.username(),"email",job.email(),"enabled",true));
                id=Objects.requireNonNull(find(job,token));
            }
            call("PUT",USERS+"/"+id+"/execute-actions-email",token,List.of("VERIFY_EMAIL","UPDATE_PASSWORD"));
        } else if (id!=null) {
            call("PUT",USERS+"/"+id,token,Map.of("enabled",false));
            call("POST",USERS+"/"+id+"/logout",token,null);
        }
        return id;
    }

    @Scheduled(fixedDelay=2000)
    public void run() {
        var jobs=db.query("""
            select person,col_email,external_ref,subject,active from identity join account_entity on id=person
            where pending and retry_at<=now() order by active,retry_at limit 10
            """,(r,n)->new Job(r.getLong(1),r.getString(2),"astra-"+r.getString(3),r.getString(4),r.getBoolean(5)));
        for (Job job:jobs) {
            try {
                String id=apply(job);
                finish(job,id,false,job.active()?"Invitation sent":"Access revoked");
            } catch (Exception e) {
                if (e instanceof InterruptedException) Thread.currentThread().interrupt();
                finish(job,null,true,e instanceof RemoteFailure f?"HTTP "+f.status+" · retry scheduled":"Unavailable · retry scheduled");
            }
        }
    }

    private void finish(Job job,String subject,boolean retry,String result) {
        tx.executeWithoutResult(s->{
            db.queryForObject("select set_config('app.actor','worker:keycloak',true)",String.class);
            db.update("""
                update identity set subject=coalesce(?,subject), pending=?, attempted=now(),outcome=?,
                attempts=attempts+1,retry_at=now()+least(30,2*(attempts+1))*interval '1 second'
                where person=? and active=? and pending
                """,subject,retry,result,job.person(),job.active());
        });
    }

    // Out-of-band changes are reported, never automatically repaired.
    @Scheduled(initialDelay=8000,fixedDelay=60000)
    public void reconcile() {
        var jobs=db.query("""
            select person,col_email,external_ref,subject,active from identity join account_entity on id=person
            where not pending and subject is not null
            """,(r,n)->new Job(r.getLong(1),r.getString(2),"astra-"+r.getString(3),r.getString(4),r.getBoolean(5)));
        if (jobs.isEmpty()) return;
        String token;
        try { token=token(); } catch(Exception unavailable) { return; }
        for (Job job:jobs) {
            String difference;
            try {
                var user=call("GET",USERS+"/"+job.subject(),token,null);
                difference=job.active()!=user.path("enabled").asBoolean() ||
                    !job.email().equalsIgnoreCase(user.path("email").asText())?"Keycloak state differs":null;
            } catch (RemoteFailure e) {
                if (e.status!=404) return;
                difference="Missing in Keycloak";
            } catch (Exception unavailable) { return; }
            String result=difference;
            tx.executeWithoutResult(s->{
                db.queryForObject("select set_config('app.actor','worker:reconciliation',true)",String.class);
                db.update("""
                    update identity set discrepancy=? where person=? and not pending and active=?
                    and discrepancy is distinct from ?
                    """,result,job.person(),job.active(),result);
            });
        }
    }
}
