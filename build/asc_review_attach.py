"""Attach store/review/*.mp4 to the App Review details of the editable iOS version (replaces older attachments)."""
import glob, os, sys
sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))
from asc_setup_common import call, upload, ApiError, BUNDLE, ROOT

app = call('GET', f'/apps?filter[bundleId]={BUNDLE}')['data'][0]['id']
vers = call('GET', f'/apps/{app}/appStoreVersions?filter[platform]=IOS&limit=10')['data']
ver = next(v for v in vers if v['attributes']['appStoreState'] not in ('READY_FOR_SALE', 'REPLACED_WITH_NEW_VERSION'))
print('version', ver['attributes']['versionString'], ver['attributes']['appStoreState'])
det = call('GET', f"/appStoreVersions/{ver['id']}/appStoreReviewDetail")['data']
print('review detail', det['id'])
for a in call('GET', f"/appStoreReviewDetails/{det['id']}/appStoreReviewAttachments")['data']:
    print('removing old', a['attributes'].get('fileName'))
    call('DELETE', f"/appStoreReviewAttachments/{a['id']}")
for f in sorted(glob.glob(os.path.join(ROOT, 'store', 'review', '*.mp4'))):
    aid = upload('/appStoreReviewAttachments', 'appStoreReviewDetail', 'appStoreReviewDetails', det['id'], f)
    print('uploaded', os.path.basename(f), aid)
import time; time.sleep(20)
for a in call('GET', f"/appStoreReviewDetails/{det['id']}/appStoreReviewAttachments")['data']:
    print('attachment', a['attributes'].get('fileName'), a['attributes'].get('assetDeliveryState'))
