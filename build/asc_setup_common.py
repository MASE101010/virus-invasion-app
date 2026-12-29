"""Shared App Store Connect API helpers."""
import hashlib, json, os, re, sys, time, traceback
import jwt, requests
sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))
from p8 import normalize

API = 'https://api.appstoreconnect.apple.com'
BUNDLE = 'com.sapirproductions.virusinvasion'
ROOT = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))
SITE = 'https://mase101010.github.io/virus-invasion-app/'
PRIVACY = 'https://mase101010.github.io/virus-invasion-app/privacy.html'
SUPPORT = 'https://sapirfamily.co.il/contact.html'
REPORT = []


def token():
    now = int(time.time())
    return jwt.encode({'iss': os.environ['ASC_ISSUER_ID'], 'iat': now, 'exp': now + 1100, 'aud': 'appstoreconnect-v1'},
                      normalize(os.environ['ASC_KEY_P8']), algorithm='ES256', headers={'kid': os.environ['ASC_KEY_ID'], 'typ': 'JWT'})


class ApiError(Exception):
    pass


def call(method, path, body=None):
    url = path if path.startswith('http') else API + (path if path.startswith('/v') else '/v1' + path)
    for attempt in range(4):
        r = requests.request(method, url, headers={'Authorization': 'Bearer ' + token(), 'Content-Type': 'application/json'},
                             data=json.dumps(body) if body is not None else None, timeout=120)
        if r.status_code in (429, 500, 502, 503, 504) and attempt < 3:
            time.sleep(3 * (attempt + 1)); continue
        break
    if r.status_code >= 300:
        raise ApiError(f'{method} {path} -> {r.status_code}: {r.text[:3000]}')
    return r.json() if r.text else {}


def step(name):
    def wrap(fn):
        try:
            res = fn(); REPORT.append(('OK', name, res or ''))
        except Exception as e:
            REPORT.append(('FAIL', name, str(e)[:600])); traceback.print_exc()
    return wrap


def upload(create_path, rel_name, rel_type, rel_id, path):
    data = open(path, 'rb').read()
    res = call('POST', create_path, {'data': {'type': create_path.strip('/').split('/')[-1],
               'attributes': {'fileName': os.path.basename(path), 'fileSize': len(data)},
               'relationships': {rel_name: {'data': {'type': rel_type, 'id': rel_id}}}}})['data']
    for op in res['attributes']['uploadOperations']:
        chunk = data[op['offset']:op['offset'] + op['length']]
        h = {x['name']: x['value'] for x in op.get('requestHeaders', [])}
        r = requests.request(op['method'], op['url'], headers=h, data=chunk, timeout=300)
        if r.status_code >= 300:
            raise ApiError(f'upload part -> {r.status_code}')
    call('PATCH', create_path + '/' + res['id'], {'data': {'type': res['type'], 'id': res['id'], 'attributes': {
        'uploaded': True, 'sourceFileChecksum': hashlib.md5(data).hexdigest()}}})
    return res['id']


