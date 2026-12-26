"""Provision only the isolated loopback development realm."""
import json, os, time, urllib.request as http, urllib.parse as url
base = 'http://127.0.0.1:18543'
def call(path, data=None, method=None, token=None):
    headers = {}
    if token: headers['Authorization'] = 'Bearer ' + token
    if data is not None and not isinstance(data,bytes):
        data = json.dumps(data).encode()
        headers['Content-Type'] = 'application/json'
    with http.urlopen(http.Request(base+path,data,headers,method=method), timeout=6) as r:
        raw = r.read()
        return json.loads(raw) if raw else None

def login():
    for _ in range(60):
        try:
            return call('/realms/master/protocol/openid-connect/token',url.urlencode(dict(
                client_id='admin-cli',grant_type='password',username='provision',
                password=os.environ['PROVISION_PASSWORD'])).encode())['access_token']
        except (OSError,ConnectionError): time.sleep(1)
    raise RuntimeError('Keycloak provisioning failed')

def admin(path, data=None, method=None):
    return call('/admin/realms/astra'+path,data,method,token)

def fixture(email):
    return dict(username=email,email=email,enabled=True,emailVerified=True,firstName='Demo',lastName='Astra',
                credentials=[dict(type='password',value=os.environ['TEST_PASSWORD'],temporary=False)])

if __name__=='__main__':
    token=login()
    if not any(r['realm']=='astra' for r in call('/admin/realms',token=token)):
        call('/admin/realms',dict(realm='astra',enabled=True,sslRequired='external',
            clients=[dict(clientId='control',publicClient=True,standardFlowEnabled=True,
                redirectUris=['http://127.0.0.1:18542/login/oauth2/code/modux'],
                attributes={'pkce.code.challenge.method':'S256'}),
                dict(clientId='synchronizer',serviceAccountsEnabled=True,standardFlowEnabled=False,
                    secret=os.environ['SYNC_SECRET'])],
            users=[fixture('admin@example.test'),fixture('reader@example.test')]),token=token)
    admin("",dict(smtpServer={"host":"mail","port":"1025","from":"access@example.test"}),"PUT")
    def client(name): return admin('/clients?clientId='+name)[0]['id']
    management='/clients/'+client('realm-management')
    account=admin('/clients/'+client('synchronizer')+'/service-account-user')['id']
    admin('/users/'+account+'/role-mappings'+management,[admin(management+'/roles/manage-users')])
    print(admin('/users?username=admin@example.test&exact=true')[0]['id'])
    gateway='permission-reader'
    if not admin('/clients?clientId='+gateway):
        admin('/clients',dict(clientId=gateway,serviceAccountsEnabled=True,standardFlowEnabled=False,
            secret=os.environ['GATEWAY_SECRET'],protocolMappers=[dict(name='control audience',
            protocol='openid-connect',protocolMapper='oidc-audience-mapper',
            config={'included.client.audience':'control','access.token.claim':'true'})]))
    with open('.local/gateway.sub','w') as f:
        print(admin('/clients/'+client(gateway)+'/service-account-user')['id'],file=f)
