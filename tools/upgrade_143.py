"""Public 1.4.2 to 1.4.3 via TeaSensei's real UI. Disposable CI emulator only."""
import os
import subprocess
import time
import xml.etree.ElementTree as ET
from pathlib import Path

PACKAGE = 'com.teasensei.app'


def adb(*args):
    return subprocess.check_output(['adb', *args], timeout=50)


def window():
    adb('shell', 'uiautomator', 'dump', '/sdcard/update.xml')
    xml = adb('shell', 'cat', '/sdcard/update.xml')
    Path('upgrade.xml').write_bytes(xml)
    return ET.fromstring(xml)


def action(label, click=True, installer=False):
    for attempt in range(24):
        try:
            root = window()
        except (ET.ParseError, subprocess.SubprocessError):
            time.sleep(1)
            continue
        for n in root.iter('node'):
            if n.get('package') not in (['com.android.packageinstaller', 'com.google.android.packageinstaller',
                                        'com.android.permissioncontroller'] if installer else [PACKAGE]):
                continue
            if label.lower() not in [n.get(k,'').lower() for k in ('text','content-desc')]:
                continue
            if n.get('enabled')!='true':
                continue
            x,y,r,b = map(int,n.get('bounds').strip('[]').replace('][',',').split(','))
            if r<=x or b<=y:
                continue
            if click:
                adb('shell','input','tap',str((x+r)//2),str((y+b)//2))
            print('Verified',label,flush=True)
            time.sleep(1)
            return
        if not installer and attempt%3==2:
            y1,y2=('1100','440') if attempt%12<6 else ('440','1100')
            adb('shell','input','swipe','370',y1,'370',y2,'350')
        time.sleep(1)
    print([(n.get('package'),n.get('text'),n.get('content-desc')) for n in root.iter('node') if n.get('text') or n.get('content-desc')][:35], flush=True)
    raise RuntimeError('Missing '+label)


if os.environ.get('CI')!='true' or adb('shell','getprop','ro.kernel.qemu').strip()!=b'1':
    raise RuntimeError('CI emulator only')
time.sleep(20)
adb('shell','wm','size','720x1600')
adb('shell','wm','density','280')
adb('shell','wm','dismiss-keyguard')
adb('install','-g','old.apk')
adb('shell','appops','set',PACKAGE,'REQUEST_INSTALL_PACKAGES','allow')
adb('shell','am','start','-W','-n',PACKAGE+'/.MainActivity')
action('Настройки')
action('Обновления')
action('Проверить обновления')
action('Загрузить обновление')
action('Установить обновление')
action('Update', installer=True)
for _ in range(45):
    if b'versionName=1.4.3' in adb('shell','dumpsys','package',PACKAGE):
        print('PackageManager confirmed upgrade to 1.4.3')
        break
    time.sleep(1)
else:
    raise RuntimeError('PackageManager did not confirm upgrade')
