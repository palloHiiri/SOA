import json
import os
import time
from urllib.error import HTTPError, URLError
from urllib.parse import urlencode
from urllib.request import Request, urlopen

BASE_URL = os.environ.get('KEYCLOAK_URL', 'http://keycloak:8080').rstrip('/')
REALM = 'railbooking'
GROUP_NAME = 'rb:base_user'
BASE_ROLES = (
    'rb:clientsSrv:baseUse',
    'rb:ticketsSrv:baseUse',
    'rb:bookingSrv:baseUse',
    'rb:ratingSrv:baseUse',
    'rb:ordersSrv:baseUse',
    'rb:paymentsSrv:baseUse',
)
ADMIN_USERNAME = os.environ['KEYCLOAK_ADMIN']
ADMIN_PASSWORD = os.environ['KEYCLOAK_ADMIN_PASSWORD']
TEST_USERNAME = os.environ.get('TEST_USER_USERNAME', '').strip()


def call(method, path, token=None, body=None, form=None):
    url = f'{BASE_URL}{path}'
    headers = {'Accept': 'application/json'}
    data = None
    if body is not None:
        data = json.dumps(body).encode()
        headers['Content-Type'] = 'application/json'
    elif form is not None:
        data = urlencode(form).encode()
        headers['Content-Type'] = 'application/x-www-form-urlencoded'
    if token:
        headers['Authorization'] = f'Bearer {token}'

    request = Request(url, data=data, headers=headers, method=method)
    try:
        with urlopen(request, timeout=15) as response:
            payload = response.read()
            return response.status, json.loads(payload) if payload else None, response.headers
    except HTTPError as error:
        payload = error.read().decode(errors='replace')
        if error.code == 404:
            return error.code, None, error.headers
        raise RuntimeError(f'{method} {path} returned HTTP {error.code}: {payload}') from error
    except (TimeoutError, URLError) as error:
        raise RuntimeError(f'{method} {path} failed: {error}') from error


def main():
    token = None
    last_error = None
    for attempt in range(30):
        try:
            status, payload, _ = call(
                'POST', '/realms/master/protocol/openid-connect/token',
                form={
                    'grant_type': 'password',
                    'client_id': 'admin-cli',
                    'username': ADMIN_USERNAME,
                    'password': ADMIN_PASSWORD,
                },
            )
            if status == 200:
                token = payload['access_token']
                break
        except Exception as error:
            last_error = error
        time.sleep(2)
    if not token:
        raise RuntimeError(f'Could not authenticate to Keycloak as realm admin: {last_error}')

    realm_path = f'/admin/realms/{REALM}'
    _, realm_config, _ = call('GET', realm_path, token)
    realm_config.update({
        'accessTokenLifespan': 900,
        'ssoSessionIdleTimeout': 1800,
        'ssoSessionMaxLifespan': 28800,
        'clientSessionIdleTimeout': 1800,
        'clientSessionMaxLifespan': 28800,
    })
    call('PUT', realm_path, token, realm_config)
    _, groups, _ = call(
        'GET', f'{realm_path}/groups?{urlencode({"search": GROUP_NAME, "exact": "true"})}', token
    )
    group = next((item for item in groups or [] if item.get('name') == GROUP_NAME), None)
    if group is None:
        status, _, headers = call('POST', f'{realm_path}/groups', token, {'name': GROUP_NAME})
        if status not in (200, 201):
            raise RuntimeError(f'Unexpected response creating {GROUP_NAME}: HTTP {status}')
        location = headers.get('Location', '')
        group_id = location.rstrip('/').split('/')[-1] if location else None
        if not group_id:
            _, groups, _ = call(
                'GET', f'{realm_path}/groups?{urlencode({"search": GROUP_NAME, "exact": "true"})}', token
            )
            group = next((item for item in groups or [] if item.get('name') == GROUP_NAME), None)
            if group is None:
                raise RuntimeError(f'Created {GROUP_NAME}, but could not retrieve it')
            group_id = group['id']
    else:
        group_id = group['id']

    _, mapped_roles, _ = call('GET', f'{realm_path}/groups/{group_id}/role-mappings/realm', token)
    mapped_names = {item.get('name') for item in mapped_roles or []}
    for role_name in BASE_ROLES:
        _, role, _ = call('GET', f'{realm_path}/roles/{role_name}', token)
        if role is None:
            raise RuntimeError(f'Realm role {role_name} does not exist')
        if role_name not in mapped_names:
            call('POST', f'{realm_path}/groups/{group_id}/role-mappings/realm', token, [role])

    _, default_groups, _ = call('GET', f'{realm_path}/default-groups', token)
    if not any(item.get('id') == group_id for item in default_groups or []):
        call('PUT', f'{realm_path}/default-groups/{group_id}', token)

    if TEST_USERNAME:
        _, users, _ = call(
            'GET', f'{realm_path}/users?{urlencode({"username": TEST_USERNAME, "exact": "true"})}', token
        )
        user = next((item for item in users or [] if item.get('username') == TEST_USERNAME), None)
        if user:
            _, memberships, _ = call('GET', f'{realm_path}/users/{user["id"]}/groups', token)
            if not any(item.get('id') == group_id for item in memberships or []):
                call('PUT', f'{realm_path}/users/{user["id"]}/groups/{group_id}', token)

    print(f'Keycloak realm {REALM} session lifetimes updated; group {GROUP_NAME} exists, has all base roles and is a default group')


if __name__ == '__main__':
    main()
