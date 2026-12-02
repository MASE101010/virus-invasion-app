"""ממלא את דף האפליקציה ב-App Store Connect דרך ה-API (אפשר להריץ שוב ושוב).
טקסטים בעברית, קטגוריה, דירוג גיל, צילומי מסך, פרטי בדיקה, מחיר חינם וזמינות בכל המדינות.
כל שלב עצמאי: כישלון באחד מדווח והשאר ממשיכים.
תוויות הפרטיות (App Privacy) לא נמצאות ב-API הציבורי וממולאות בדפדפן.
סביבה: ASC_KEY_ID, ASC_ISSUER_ID, ASC_KEY_P8, ואופציונלי RELEASE_TYPE (MANUAL / AFTER_APPROVAL)."""
import hashlib, json, os, re, sys, time, traceback
import jwt, requests
sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))
from p8 import normalize

API = 'https://api.appstoreconnect.apple.com'
BUNDLE = 'com.sapirproductions.virusinvasion'
ROOT = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))
SITE = 'https://mase101010.github.io/virus-invasion-app/'
PRIVACY = 'https://mase101010.github.io/virus-invasion-app/privacy.html'
SUPPORT = SITE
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


def section(txt, name):
    m = re.search(r'## ' + re.escape(name) + r'[^\n]*\n(.*?)(?=\n## |\Z)', txt, re.S)
    return m.group(1).strip() if m else ''


LIST = open(os.path.join(ROOT, 'store', 'listing-app-store.md'), encoding='utf8').read()
DESC = section(LIST, 'תיאור (עד 4000 תווים)')
PROMO = section(LIST, 'טקסט קידום (עד 170 תווים)')
KEYWORDS = section(LIST, 'מילות מפתח')
SUBTITLE = section(LIST, 'כותרת משנה (עד 30 תווים)')
WHATS_NEW = section(LIST, 'מה חדש בגרסה הזו')
NOTES = ('No account is needed. All progress is stored on the device. Drag a finger to move the ship; it fires automatically. '
         'Ads are served by Google AdMob: a banner only on menu screens (never during gameplay, and it sits below the game, never over it), '
         'an interstitial every few levels, and optional rewarded ads (unlock a ship, start with extra power, one revive). '
         'On first launch the app shows the Google UMP consent form where required and then the App Tracking Transparency prompt; '
         'declining is fully supported. In-app purchases (non-consumable): six ships (ship_*) and everything_pack (no ads + all ships). '
         'Restore purchases is in Settings. The app supports Hebrew and English (toggle in Settings).')
NAME = 'פלישת הוירוסים'

app = call('GET', f'/apps?filter[bundleId]={BUNDLE}')['data']
if not app:
    sys.exit('App not found in App Store Connect: ' + BUNDLE)
APP = app[0]['id']
print('app', APP, flush=True)

infos = call('GET', f'/apps/{APP}/appInfos')['data']
INFO = next(i for i in infos if i['attributes'].get('appStoreState') not in ('READY_FOR_SALE', 'REPLACED_WITH_NEW_INFO'))['id']

vers = call('GET', f'/apps/{APP}/appStoreVersions?filter[platform]=IOS')['data']
EDITABLE = ('PREPARE_FOR_SUBMISSION', 'DEVELOPER_REJECTED', 'REJECTED', 'METADATA_REJECTED', 'INVALID_BINARY')
VER = next(v for v in vers if (v['attributes'].get('appVersionState') or v['attributes'].get('appStoreState')) in EDITABLE)
VID = VER['id']
print('version', VID, flush=True)
VLOC = {}


@step('content rights + primary language')
def _():
    call('PATCH', f'/apps/{APP}', {'data': {'type': 'apps', 'id': APP, 'attributes': {
        'contentRightsDeclaration': 'DOES_NOT_USE_THIRD_PARTY_CONTENT', 'primaryLocale': 'he'}}})


@step('category Games > Action (secondary Casual)')
def _():
    call('PATCH', f'/appInfos/{INFO}', {'data': {'type': 'appInfos', 'id': INFO, 'relationships': {
        'primaryCategory': {'data': {'type': 'appCategories', 'id': 'GAMES'}},
        'primarySubcategoryOne': {'data': {'type': 'appCategories', 'id': 'GAMES_ACTION'}},
        'primarySubcategoryTwo': {'data': {'type': 'appCategories', 'id': 'GAMES_CASUAL'}}}}})


@step('app info texts (name, subtitle, privacy URL)')
def _():
    have = {l['attributes']['locale']: l['id'] for l in call('GET', f'/appInfos/{INFO}/appInfoLocalizations')['data']}
    att = {'name': NAME, 'subtitle': SUBTITLE[:30], 'privacyPolicyUrl': PRIVACY}
    if 'he' in have:
        call('PATCH', f"/appInfoLocalizations/{have['he']}", {'data': {'type': 'appInfoLocalizations', 'id': have['he'], 'attributes': att}})
    else:
        att['locale'] = 'he'
        call('POST', '/appInfoLocalizations', {'data': {'type': 'appInfoLocalizations', 'attributes': att,
             'relationships': {'appInfo': {'data': {'type': 'appInfos', 'id': INFO}}}}})
    return 'he'


@step('age rating (no objectionable content, contains ads)')
def _():
    ar = call('GET', f'/appInfos/{INFO}/ageRatingDeclaration')['data']['id']
    fields = dict(alcoholTobaccoOrDrugUseOrReferences='NONE', contests='NONE', gamblingSimulated='NONE',
                  horrorOrFearThemes='NONE', matureOrSuggestiveThemes='NONE', medicalOrTreatmentInformation='NONE',
                  profanityOrCrudeHumor='NONE', sexualContentGraphicAndNudity='NONE', sexualContentOrNudity='NONE',
                  violenceCartoonOrFantasy='INFREQUENT_OR_MILD', violenceRealistic='NONE',
                  violenceRealisticProlongedGraphicOrSadistic='NONE', gunsOrOtherWeapons='NONE',
                  gambling=False, unrestrictedWebAccess=False, lootBox=False, messagingAndChat=False,
                  parentalControls=False, ageAssurance=False, userGeneratedContent=False, advertising=True,
                  healthOrWellnessTopics=False, socialMedia=False, kidsAgeBand=None)
    dropped = []
    for attempt in range(12):
        try:
            call('PATCH', f'/ageRatingDeclarations/{ar}', {'data': {'type': 'ageRatingDeclarations', 'id': ar, 'attributes': fields}})
            return 'saved' + (' (skipped: ' + ', '.join(dropped) + ')' if dropped else '')
        except ApiError as e:
            msg = str(e)
            req = re.findall(r"value for the attribute '(\w+)'", msg)
            if req:
                for k in req:
                    fields[k] = None if k == 'kidsAgeBand' else 'NONE'
                print('added required:', req, flush=True)
                continue
            ptrs = [p for p in re.findall(r'/data/attributes/(\w+)', msg) if p in fields]
            if not ptrs:
                raise
            for p in ptrs:
                fields.pop(p, None); dropped.append(p)
            print('dropped:', ptrs, msg[:300], flush=True)
    raise ApiError('age rating: too many retries')


@step('version (number, copyright, release type)')
def _():
    v = open(os.path.join(ROOT, 'version.txt')).read().strip()
    call('PATCH', f'/appStoreVersions/{VID}', {'data': {'type': 'appStoreVersions', 'id': VID, 'attributes': {
        'versionString': v, 'copyright': '2026 Sapir Productions',
        'releaseType': os.environ.get('RELEASE_TYPE', 'AFTER_APPROVAL')}}})
    return v


@step('store texts (description, keywords, promo, URLs)')
def _():
    have = {l['attributes']['locale']: l['id'] for l in call('GET', f'/appStoreVersions/{VID}/appStoreVersionLocalizations')['data']}
    att = {'description': DESC, 'keywords': KEYWORDS[:100], 'promotionalText': PROMO[:170],
           'supportUrl': SUPPORT, 'marketingUrl': SITE, 'whatsNew': WHATS_NEW[:4000]}
    if 'he' in have:
        VLOC['he'] = have['he']
        try:
            call('PATCH', f"/appStoreVersionLocalizations/{have['he']}", {'data': {'type': 'appStoreVersionLocalizations', 'id': have['he'], 'attributes': att}})
        except ApiError:
            att.pop('whatsNew')  # הגרסה הראשונה לא מקבלת "מה חדש"
            call('PATCH', f"/appStoreVersionLocalizations/{have['he']}", {'data': {'type': 'appStoreVersionLocalizations', 'id': have['he'], 'attributes': att}})
    else:
        att['locale'] = 'he'; att.pop('whatsNew', None)
        VLOC['he'] = call('POST', '/appStoreVersionLocalizations', {'data': {'type': 'appStoreVersionLocalizations', 'attributes': att,
                          'relationships': {'appStoreVersion': {'data': {'type': 'appStoreVersions', 'id': VID}}}}})['data']['id']
    return ', '.join(VLOC)


@step('screenshots iPhone 6.9"')
def _():
    d = os.path.join(ROOT, 'store', 'screenshots-app-store')
    shots = sorted(f for f in os.listdir(d) if f.endswith('.png'))
    if not shots:
        raise ApiError('no screenshots in store/screenshots-app-store')
    done = []
    for loc, lid in VLOC.items():
        sets = call('GET', f'/appStoreVersionLocalizations/{lid}/appScreenshotSets')['data']
        s = next((x for x in sets if x['attributes']['screenshotDisplayType'] == 'APP_IPHONE_67'), None)
        if s:
            existing = call('GET', f"/appScreenshotSets/{s['id']}/appScreenshots")['data']
            if len(existing) >= len(shots):
                done.append(loc + ' (already there)'); continue
            for e in existing:
                call('DELETE', f"/appScreenshots/{e['id']}")
            sid = s['id']
        else:
            sid = call('POST', '/appScreenshotSets', {'data': {'type': 'appScreenshotSets', 'attributes': {'screenshotDisplayType': 'APP_IPHONE_67'},
                       'relationships': {'appStoreVersionLocalization': {'data': {'type': 'appStoreVersionLocalizations', 'id': lid}}}}})['data']['id']
        ids = [upload('/appScreenshots', 'appScreenshotSet', 'appScreenshotSets', sid, os.path.join(d, f)) for f in shots]
        call('PATCH', f'/appScreenshotSets/{sid}/relationships/appScreenshots',
             {'data': [{'type': 'appScreenshots', 'id': i} for i in ids]})
        done.append(f'{loc} ({len(ids)})')
    return ', '.join(done)


@step('App Review info (no login, notes, contact)')
def _():
    att = {'contactFirstName': 'Michael', 'contactLastName': 'Sapir', 'contactPhone': '+972533384144',
           'contactEmail': 'social@sapirfamily.co.il', 'demoAccountRequired': False, 'notes': NOTES[:4000]}
    try:
        d = call('GET', f'/appStoreVersions/{VID}/appStoreReviewDetail')['data']
    except ApiError:
        d = None
    if d:
        call('PATCH', f"/appStoreReviewDetails/{d['id']}", {'data': {'type': 'appStoreReviewDetails', 'id': d['id'], 'attributes': att}})
    else:
        call('POST', '/appStoreReviewDetails', {'data': {'type': 'appStoreReviewDetails', 'attributes': att,
             'relationships': {'appStoreVersion': {'data': {'type': 'appStoreVersions', 'id': VID}}}}})


@step('price: free')
def _():
    try:
        if call('GET', f'/apps/{APP}/appPriceSchedule')['data']:
            return 'already set'
    except ApiError:
        pass
    pts = call('GET', f'/apps/{APP}/appPricePoints?filter[territory]=USA&limit=5')['data']
    free = next(p for p in pts if float(p['attributes']['customerPrice']) == 0)
    call('POST', '/appPriceSchedules', {
        'data': {'type': 'appPriceSchedules', 'relationships': {
            'app': {'data': {'type': 'apps', 'id': APP}},
            'baseTerritory': {'data': {'type': 'territories', 'id': 'USA'}},
            'manualPrices': {'data': [{'type': 'appPrices', 'id': '${p0}'}]}}},
        'included': [{'type': 'appPrices', 'id': '${p0}', 'attributes': {'startDate': None},
                      'relationships': {'appPricePoint': {'data': {'type': 'appPricePoints', 'id': free['id']}}}}]})


@step('availability: all countries')
def _():
    try:
        call('GET', f'/apps/{APP}/appAvailabilityV2')
        return 'already set'
    except ApiError:
        pass
    terr, url = [], '/territories?limit=200'
    while url:
        r = call('GET', url); terr += [t['id'] for t in r['data']]; url = r.get('links', {}).get('next')
    inc = [{'type': 'territoryAvailabilities', 'id': f'${{t{i}}}', 'attributes': {'available': True},
            'relationships': {'territory': {'data': {'type': 'territories', 'id': t}}}} for i, t in enumerate(terr)]
    call('POST', '/v2/appAvailabilities', {'data': {'type': 'appAvailabilities', 'attributes': {'availableInNewTerritories': True},
         'relationships': {'app': {'data': {'type': 'apps', 'id': APP}},
                           'territoryAvailabilities': {'data': [{'type': 'territoryAvailabilities', 'id': x['id']} for x in inc]}}},
         'included': inc})
    return f'{len(terr)} territories'


print('\n===== SUMMARY =====')
for s, n, r in REPORT:
    print(f'[{s}] {n}: {r}')
if any(s == 'FAIL' for s, _, _ in REPORT):
    sys.exit(1)
