"""Android upload key for cloud builds, stored encrypted in store/signing/upload.jks.enc.
The encryption key is derived from the ASC_KEY_P8 secret, so only one GitHub secret is needed.
First run: creates a new upload keystore, stores it encrypted (the workflow commits it).
Later runs: decrypts it. Writes android/upload.jks + android/keystore.properties."""
import base64, hashlib, json, os, secrets, subprocess, sys
sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))
from p8 import normalize
from cryptography.fernet import Fernet

ROOT = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))
ENC = os.path.join(ROOT, 'store', 'signing', 'upload.jks.enc')
JKS = os.path.join(ROOT, 'android', 'upload.jks')
PROPS = os.path.join(ROOT, 'android', 'keystore.properties')


def fernet():
    k = hashlib.sha256(('vi-android-upload|' + normalize(os.environ['ASC_KEY_P8'])).encode()).digest()
    return Fernet(base64.urlsafe_b64encode(k))


def main():
    f = fernet()
    new = False
    if os.path.exists(ENC):
        blob = json.loads(f.decrypt(open(ENC, 'rb').read()))
        open(JKS, 'wb').write(base64.b64decode(blob['jks']))
        pw, alias = blob['password'], blob['alias']
    else:
        pw, alias = secrets.token_urlsafe(24), 'upload'
        if os.path.exists(JKS):
            os.remove(JKS)
        subprocess.run(['keytool', '-genkeypair', '-v', '-keystore', JKS, '-storetype', 'PKCS12',
                        '-alias', alias, '-keyalg', 'RSA', '-keysize', '4096', '-validity', '10000',
                        '-storepass', pw, '-keypass', pw,
                        '-dname', 'CN=Sapir Productions, O=Sapir Productions, C=IL'], check=True,
                       stdout=subprocess.DEVNULL)
        blob = {'jks': base64.b64encode(open(JKS, 'rb').read()).decode(), 'password': pw, 'alias': alias}
        os.makedirs(os.path.dirname(ENC), exist_ok=True)
        open(ENC, 'wb').write(f.encrypt(json.dumps(blob).encode()))
        new = True
        print('created a new upload keystore and stored it encrypted')
    open(PROPS, 'w').write(f'storeFile=upload.jks\nstorePassword={pw}\nkeyAlias={alias}\nkeyPassword={pw}\n')
    if os.environ.get('GITHUB_OUTPUT'):
        with open(os.environ['GITHUB_OUTPUT'], 'a') as o:
            o.write(f'new_key={"true" if new else "false"}\n')


if __name__ == '__main__':
    main()
