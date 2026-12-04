import re
import shutil
import sys

from PIL import Image

run = sys.argv[1] if len(sys.argv) > 1 else '1'

# 1) Permisos y servicio en el manifiesto
p = 'android/app/src/main/AndroidManifest.xml'
s = open(p, encoding='utf-8').read()
perms = ['FOREGROUND_SERVICE', 'FOREGROUND_SERVICE_MEDIA_PLAYBACK', 'POST_NOTIFICATIONS', 'WAKE_LOCK', 'CAMERA', 'READ_MEDIA_AUDIO']
add = ''.join('<uses-permission android:name="android.permission.%s" />\n    ' % x for x in perms)
add += '<uses-permission android:name="android.permission.READ_EXTERNAL_STORAGE" android:maxSdkVersion="32" />\n    '
add += '<uses-feature android:name="android.hardware.camera" android:required="false" />\n    '
s = s.replace('<application', add + '<application', 1)
s = re.sub(r'<application\b', '<application android:usesCleartextTraffic="true"', s, count=1)
s = s.replace('</application>', '<service android:name=".SonService" android:exported="false" android:foregroundServiceType="mediaPlayback" />\n    </application>', 1)
open(p, 'w', encoding='utf-8').write(s)

# 2) Iconos
r = 'android/app/src/main/res'
shutil.rmtree(r + '/mipmap-anydpi-v26', ignore_errors=True)
im = Image.open('icon-maskable.png').convert('RGBA')
for d, sz in {'mdpi': 48, 'hdpi': 72, 'xhdpi': 96, 'xxhdpi': 144, 'xxxhdpi': 192}.items():
    x = im.resize((sz, sz), Image.LANCZOS)
    for n in ('ic_launcher', 'ic_launcher_round'):
        x.save('%s/mipmap-%s/%s.png' % (r, d, n))

# 3) Version y firma fija
ver = re.search(r"const VER='([0-9.]+)'", open('index.html', encoding='utf-8').read()).group(1)
g = 'android/app/build.gradle'
s = open(g, encoding='utf-8').read()
s = re.sub(r'versionCode \d+', 'versionCode ' + run, s, count=1)
s = re.sub(r'versionName "[^"]*"', 'versionName "' + ver + '"', s, count=1)
blk = """android {
    signingConfigs {
        debug {
            storeFile file(System.getProperty('user.home') + '/.android/debug.keystore')
            storePassword 'android'
            keyAlias 'androiddebugkey'
            keyPassword 'android'
        }
    }
"""
s, n = re.subn(r'^android \{\n', lambda m: blk, s, count=1, flags=re.M)
assert n == 1, 'no encontre el bloque android en build.gradle'
open(g, 'w', encoding='utf-8').write(s)
print('listo: version', ver, 'codigo', run)
