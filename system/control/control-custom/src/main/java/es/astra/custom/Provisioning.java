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

// Any number of instances: each takes work for a while (a lease), so no lock is held during remote calls,
// and a result counts only if what was asked for is still wanted.
// The durable work item stores the desired state, not an ordered list of stale requests.
@Component @EnableScheduling
class Provisioning {
    private final String root;
    private final String realm;
    private final String users;
    private final String client_id;
    private final String prefix;
    private final HttpClient client=HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(2)).build();
    private final ObjectMapper json=new ObjectMapper();
    private final JdbcTemplate db;
    private final TransactionTemplate tx;
    private final String secret;

    Provisioning(JdbcTemplate db, TransactionTemplate tx, @Value("${MODUX_PROVISIONER_SECRET}") String secret,
            @Value("${MODUX_IDP_BACKCHANNEL:${MODUX_IDP_ISSUER:http://localhost:18643/realms/access}}") String issuer,
            @Value("${MODUX_PROVISIONER_ID:access-provisioner}") String client_id,
            @Value("${MODUX_PROVISIONER_USER_PREFIX:access-}") String prefix) {
        this.db=db;
        this.tx=tx;
        this.secret=secret;
        this.client_id=client_id;
        this.prefix=prefix;
        int at=issuer.indexOf("/realms/");
        if (at<0) throw new IllegalStateException("The issuer is not a Keycloak realm: "+issuer);
        this.root=issuer.substring(0,at);
        this.realm=issuer.substring(at);
        this.users="/admin"+realm+"/users";
    }

    record Job(long person,String email,String username,String subject,boolean active) {}
    static class RemoteFailure extends Exception {
        final int status;
        RemoteFailure(int status) { this.status=status; }
    }

    private JsonNode call(String method,String path,String token,Object payload) throws Exception {
        var request=HttpRequest.newBuilder(URI.create(root+path)).timeout(Duration.ofSeconds(4));
        if (token==null) request.header("Content-Type","application/x-www-form-urlencoded");
        else request.header("Authorization","Bearer "+token).header("Content-Type","application/json");
        var body=payload==null?HttpRequest.BodyPublishers.noBody():HttpRequest.BodyPublishers.ofString(
            token==null?payload.toString():json.writeValueAsString(payload));
        var response=client.send(request.method(method,body).build(),HttpResponse.BodyHandlers.ofString());
        if (response.statusCode()/100!=2) throw new RemoteFailure(response.statusCode());
        return json.readTree(response.body());
    }

    private String token() throws Exception {
        return call("POST",realm+"/protocol/openid-connect/token",null,
            "grant_type=client_credentials&client_id="+client_id+"&client_secret="+
            URLEncoder.encode(secret,java.nio.charset.StandardCharsets.UTF_8)).required("access_token").asText();
    }

    private String find(Job job,String token) throws Exception {
        var found=call("GET",users+"?exact=true&username="+job.username(),token,null);
        if (found.isEmpty()) return null;
        var user=found.get(0);
        if (!job.email().equalsIgnoreCase(user.path("email").asText()) ||
            !job.username().equals(user.path("username").asText())) throw new RemoteFailure(409);
        return user.required("id").asText();
    }

    private String apply(Job job) throws Exception {
        String token=token();
        String id=job.subject()==null?find(job,token):job.subject();
        if (job.active()) {
            if (id==null) {
                call("POST",users,token,Map.of("username",job.username(),"email",job.email(),"enabled",true));
                id=Objects.requireNonNull(find(job,token));
            }
            call("PUT",users+"/"+id+"/execute-actions-email",token,List.of("VERIFY_EMAIL","UPDATE_PASSWORD"));
        } else if (id!=null) {
            call("PUT",users+"/"+id,token,Map.of("enabled",false));
            call("POST",users+"/"+id+"/logout",token,null);
        }
        return id;
    }

    @Scheduled(fixedDelay=2000)
    public void run() {
        var jobs=db.query("""
            with taken as (
              insert into provisioning_lease(person,until)
                select person,now()+interval '1 minute' from identity
                where pending and retry_at<=now() order by active,retry_at limit 10
              on conflict(person) do update set until=excluded.until where provisioning_lease.until<now()
              returning person)
            select i.person,col_email,external_ref,subject,active from taken join identity i using(person)
            join account_entity on id=i.person order by active
            """,(r,n)->new Job(r.getLong(1),r.getString(2),prefix+r.getString(3),r.getString(4),r.getBoolean(5)));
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
            db.update("delete from provisioning_lease where person=?",job.person());
        });
    }

    // Out-of-band changes are reported, never automatically repaired.
    @Scheduled(initialDelay=8000,fixedDelay=60000)
    public void reconcile() {
        var jobs=db.query("""
            select person,col_email,external_ref,subject,active from identity join account_entity on id=person
            where not pending and subject is not null
            """,(r,n)->new Job(r.getLong(1),r.getString(2),prefix+r.getString(3),r.getString(4),r.getBoolean(5)));
        if (jobs.isEmpty()) return;
        String token;
        try { token=token(); } catch(Exception unavailable) { return; }
        for (Job job:jobs) {
            String difference;
            try {
                var user=call("GET",users+"/"+job.subject(),token,null);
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
