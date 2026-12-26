import json
from urllib.error import HTTPError
from urllib.parse import urlencode
from urllib.request import Request, urlopen
from uuid import uuid4

AUTH = 'http://127.0.0.1:9099/identitytoolkit.googleapis.com/v1'
DB = 'http://127.0.0.1:9000/reports'
NS = 'demo-campusfind-default-rtdb'
MISSING = object()


def request(method, url, payload=MISSING):
    body = None if payload is MISSING else json.dumps(payload).encode()
    req = Request(url, data=body, headers={'Content-Type': 'application/json'}, method=method)
    try:
        with urlopen(req, timeout=10) as response:
            return response.status, json.load(response)
    except HTTPError as error:
        return error.code, None


def signup(label):
    status, data = request('POST', AUTH + '/accounts:signUp?key=demo-campusfind', {
        'email': f'{label}-{uuid4().hex}@example.test',
        'password': uuid4().hex,
        'returnSecureToken': True,
    })
    assert status == 200, ('signup', status)
    return data['localId'], data['idToken']


def db(method, path='', token=None, item=MISSING):
    params = {'ns': NS}
    if token:
        params['auth'] = token
    return request(method, f'{DB}{path}.json?{urlencode(params)}', item)


def deny(result):
    assert result[0] in (401, 403), result


def main():
    owner, alice = signup('owner')
    other, bob = signup('viewer')
    deny(db('GET'))
    item = {
        'ownerUid': owner, 'kind': 'Found', 'state': 'Open', 'zone': 'Library',
        'category': 'Accessories', 'title': 'Synthetic blue bottle',
        'details': 'Empty bottle beside the reading tables',
        'createdAt': {'.sv': 'timestamp'}, 'tag': 'CF-DEMO-001',
        'latE3': 3073, 'lngE3': 101498,
    }
    deny(db('POST', token=bob, item=item))
    deny(db('POST', token=alice, item=dict(item, state='Returned')))
    deny(db('POST', token=alice, item=dict(item, details='Email synthetic@example.test')))
    deny(db('POST', token=alice, item=dict(item, address='Synthetic address')))
    status, data = db('POST', token=alice, item=item)
    assert status == 200, (status, data)
    path = '/' + data['name']
    try:
        status, saved = db('GET', path, bob)
        assert status == 200 and saved['title'] == item['title'] and isinstance(saved['createdAt'], (int, float)), (status, saved)
        status, board = db('GET', token=bob)
        assert status == 200 and data['name'] in board, status
        deny(db('PUT', path, bob, dict(saved, title='Non-owner edit')))
        deny(db('DELETE', path, bob))
        deny(db('PUT', path + '/ownerUid', alice, other))
        deny(db('PUT', path + '/latE3', alice, 3073.28))
        deny(db('DELETE', path + '/latE3', alice))
        edited = dict(saved, title='Edited blue bottle')
        assert db('PUT', path, alice, edited)[0] == 200
        assert db('PUT', path + '/state', alice, 'Returned')[0] == 200
        assert db('GET', path, bob)[1]['state'] == 'Returned'
        deny(db('PUT', path + '/state', alice, 'Open'))
    finally:
        assert db('DELETE', path, alice)[0] == 200
    assert db('GET', path, bob) == (200, None)
    print('RTDB rules passed: authentication, sharing, ownership, validation, and lifecycle')


if __name__ == '__main__':
    main()
