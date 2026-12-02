"""If the iOS version is approved and waiting for a manual release, release it. Safe to run any number of times."""
import os, sys
sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))
from asc_setup_common import call, BUNDLE

app = call('GET', f'/apps?filter[bundleId]={BUNDLE}')['data'][0]['id']
for v in call('GET', f'/apps/{app}/appStoreVersions?filter[platform]=IOS&limit=10')['data']:
    st = v['attributes']['appStoreState']
    print(v['attributes']['versionString'], st)
    if st == 'PENDING_DEVELOPER_RELEASE':
        call('POST', '/appStoreVersionReleaseRequests', {'data': {'type': 'appStoreVersionReleaseRequests',
             'relationships': {'appStoreVersion': {'data': {'type': 'appStoreVersions', 'id': v['id']}}}}})
        print('RELEASED', v['attributes']['versionString'])
