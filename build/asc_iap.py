"""Creates the six non-consumable in-app purchases in App Store Connect (idempotent; safe to rerun).
Each one gets: Hebrew + English names, a price (base territory Israel), availability everywhere,
and an App Review screenshot. The first IAPs are reviewed together with the first app version."""
import hashlib, json, os, sys, time, traceback
import requests
sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))
from asc_setup_common import call, ApiError, upload, BUNDLE, ROOT

PRODUCTS = [
    # productId, price ILS, he name, he desc, en name, en desc, screenshot
    ('everything_pack', '29.90', 'חבילת הכל', 'בלי פרסומות וכל החלליות פתוחות', 'Everything Pack', 'No ads and every ship unlocked', 'review-pack.png'),
    ('ship_michael', '4.90', 'חללית: מיכאל', 'פותח את החללית מיכאל', 'Ship: Michael', 'Unlocks the Michael ship', 'review-ship.png'),
    ('ship_shiran', '4.90', 'חללית: שירן', 'פותח את החללית שירן', 'Ship: Shiran', 'Unlocks the Shiran ship', 'review-ship.png'),
    ('ship_alin', '4.90', 'חללית: אלין', 'פותח את החללית אלין', 'Ship: Alin', 'Unlocks the Alin ship', 'review-ship.png'),
    ('ship_elroei', '4.90', 'חללית: אלרועי', 'פותח את החללית אלרועי', 'Ship: Elroei', 'Unlocks the Elroei ship', 'review-ship.png'),
    ('ship_elaor', '4.90', 'חללית: אלאור', 'פותח את החללית אלאור', 'Ship: Elaor', 'Unlocks the Elaor ship', 'review-ship.png'),
]
REPORT = []

app = call('GET', f'/apps?filter[bundleId]={BUNDLE}')['data']
if not app:
    sys.exit('App not found in App Store Connect: ' + BUNDLE)
APP = app[0]['id']

existing = {}
url = f'/apps/{APP}/inAppPurchasesV2?limit=200'
while url:
    r = call('GET', url)
    for i in r['data']:
        existing[i['attributes']['productId']] = i
    url = r.get('links', {}).get('next')
print('existing IAPs:', list(existing), flush=True)

TERRS = None


def territories():
    global TERRS
    if TERRS is None:
        TERRS, u = [], '/territories?limit=200'
        while u:
            r = call('GET', u); TERRS += [t['id'] for t in r['data']]; u = r.get('links', {}).get('next')
    return TERRS


for pid, price, he_n, he_d, en_n, en_d, shot in PRODUCTS:
    def step(name, fn):
        try:
            res = fn(); REPORT.append(('OK', f'{pid}: {name}', res or ''))
        except Exception as e:
            REPORT.append(('FAIL', f'{pid}: {name}', str(e)[:700])); traceback.print_exc()

    if pid in existing:
        IID = existing[pid]['id']
        REPORT.append(('OK', f'{pid}: exists', existing[pid]['attributes'].get('state', '')))
    else:
        try:
            IID = call('POST', '/v2/inAppPurchases', {'data': {'type': 'inAppPurchases', 'attributes': {
                'name': en_n, 'productId': pid, 'inAppPurchaseType': 'NON_CONSUMABLE', 'familySharable': False,
                'reviewNote': 'Unlocks content permanently. Buy it from the Hangar (ships) or the main menu (Everything Pack). '
                              'Restore purchases is in Settings.'},
                'relationships': {'app': {'data': {'type': 'apps', 'id': APP}}}}})['data']['id']
            REPORT.append(('OK', f'{pid}: created', IID))
        except Exception as e:
            REPORT.append(('FAIL', f'{pid}: create', str(e)[:700])); continue

    def locs():
        have = {l['attributes']['locale']: l['id'] for l in call('GET', f'/v2/inAppPurchases/{IID}/inAppPurchaseLocalizations')['data']}
        for loc, n, d in (('he', he_n, he_d), ('en-US', en_n, en_d)):
            att = {'name': n[:35], 'description': d[:55]}
            if loc in have:
                call('PATCH', f'/inAppPurchaseLocalizations/{have[loc]}', {'data': {'type': 'inAppPurchaseLocalizations', 'id': have[loc], 'attributes': att}})
            else:
                att['locale'] = loc
                call('POST', '/inAppPurchaseLocalizations', {'data': {'type': 'inAppPurchaseLocalizations', 'attributes': att,
                     'relationships': {'inAppPurchaseV2': {'data': {'type': 'inAppPurchases', 'id': IID}}}}})
        return 'he, en-US'
    step('localizations', locs)

    def prices():
        try:
            sch = call('GET', f'/v2/inAppPurchases/{IID}/iapPriceSchedule')['data']
            if sch:
                man = call('GET', f"/inAppPurchasePriceSchedules/{sch['id']}/manualPrices?limit=5")['data']
                if man:
                    return 'already set'
        except ApiError:
            pass
        pp, u = None, f'/v2/inAppPurchases/{IID}/pricePoints?filter[territory]=ISR&limit=8000'
        while u and not pp:
            r = call('GET', u)
            pp = next((x for x in r['data'] if abs(float(x['attributes']['customerPrice']) - float(price)) < 0.001), None)
            u = r.get('links', {}).get('next')
        if not pp:
            raise ApiError('no ISR price point ' + price)
        call('POST', '/inAppPurchasePriceSchedules', {
            'data': {'type': 'inAppPurchasePriceSchedules', 'relationships': {
                'inAppPurchase': {'data': {'type': 'inAppPurchases', 'id': IID}},
                'baseTerritory': {'data': {'type': 'territories', 'id': 'ISR'}},
                'manualPrices': {'data': [{'type': 'inAppPurchasePrices', 'id': '${p0}'}]}}},
            'included': [{'type': 'inAppPurchasePrices', 'id': '${p0}', 'attributes': {'startDate': None},
                          'relationships': {'inAppPurchaseV2': {'data': {'type': 'inAppPurchases', 'id': IID}},
                                            'inAppPurchasePricePoint': {'data': {'type': 'inAppPurchasePricePoints', 'id': pp['id']}}}}]})
        return f'ILS {price}'
    step('price', prices)

    def avail():
        try:
            if call('GET', f'/v2/inAppPurchases/{IID}/inAppPurchaseAvailability')['data']:
                return 'already set'
        except ApiError:
            pass
        call('POST', '/inAppPurchaseAvailabilities', {'data': {'type': 'inAppPurchaseAvailabilities',
             'attributes': {'availableInNewTerritories': True},
             'relationships': {'inAppPurchase': {'data': {'type': 'inAppPurchases', 'id': IID}},
                               'availableTerritories': {'data': [{'type': 'territories', 'id': t} for t in territories()]}}}})
        return f'{len(territories())} territories'
    step('availability', avail)

    def screenshot():
        try:
            cur = call('GET', f'/v2/inAppPurchases/{IID}/appStoreReviewScreenshot')['data']
            if cur:
                call('DELETE', f"/inAppPurchaseAppStoreReviewScreenshots/{cur['id']}")
        except ApiError:
            pass
        upload('/inAppPurchaseAppStoreReviewScreenshots', 'inAppPurchaseV2', 'inAppPurchases', IID,
               os.path.join(ROOT, 'store', 'iap', shot))
        return shot
    step('review screenshot', screenshot)

print('\n===== IAP SUMMARY =====')
for s, n, r in REPORT:
    print(f'[{s}] {n}: {r}')
if any(s == 'FAIL' for s, _, _ in REPORT):
    sys.exit(1)
