"""Timer music and journal smoke on a disposable CI emulator, never an owner's phone."""
import os
import pathlib
import re
import subprocess
import time
import xml.etree.ElementTree as ET

PACKAGE = 'com.teasensei.app'
OUT = pathlib.Path('timer-music-smoke')


def adb(*args):
    return subprocess.check_output(['adb', *args], stderr=subprocess.STDOUT, timeout=30)


def hierarchy():
    adb('shell', 'uiautomator', 'dump', '/sdcard/timer-music-smoke.xml')
    data = adb('shell', 'cat', '/sdcard/timer-music-smoke.xml')
    (OUT / 'hierarchy.xml').write_bytes(data)
    return ET.fromstring(data)


def norm(value):
    return ' '.join((value or '').split())


def find(label, scroll=True):
    deadline = time.monotonic() + 70
    attempt = 0
    while time.monotonic() < deadline:
        try:
            root = hierarchy()
        except (subprocess.SubprocessError, ET.ParseError) as error:
            print('Waiting for Android UI:', type(error).__name__, str(getattr(error,'output',b''))[-400:], flush=True)
            time.sleep(1)
            continue
        nodes = list(root.iter('node'))
        if any("Quickstep isn't responding" in (node.get('text') or '') for node in nodes):
            for node in nodes:
                if norm(node.get('text')) == 'Close app':
                    box = [int(x) for x in re.findall(r'\d+', node.get('bounds', ''))]
                    adb('shell', 'input', 'tap', str((box[0]+box[2])//2), str((box[1]+box[3])//2))
                    adb('shell', 'am', 'start', '-W', '-n', PACKAGE + '/.MainActivity')
                    break
            continue
        for node in root.iter('node'):
            if norm(label) in (norm(node.get('text')), norm(node.get('content-desc'))) or (node.get('clickable') == 'true' and norm(label) in norm(node.get('text'))):
                box = [int(x) for x in re.findall(r'\d+', node.get('bounds', ''))]
                if len(box) == 4 and box[2] > box[0] and box[3] > box[1]:
                    return node, box
        if scroll:
            for node in root.iter('node'):
                if node.get('scrollable') == 'true':
                    box = [int(x) for x in re.findall(r'\d+', node.get('bounds', ''))]
                    x = (box[0] + box[2]) // 2
                    high, low = box[1] + (box[3]-box[1])//5, box[3] - (box[3]-box[1])//5
                    start, end = (low, high) if attempt % 14 < 7 else (high, low)
                    adb('shell', 'input', 'swipe', str(x), str(start), str(x), str(end), '250')
                    break
        time.sleep(.5)
        attempt += 1
    print(adb('shell', 'dumpsys', 'activity', 'top')[:500], flush=True)
    raise RuntimeError('Missing ' + label)


def tap(label):
    _, box = find(label)
    adb('shell', 'input', 'tap', str((box[0]+box[2])//2), str((box[1]+box[3])//2))
    time.sleep(.6)
    print('Tapped:', label, flush=True)


def snapshot(name):
    (OUT / (name + '.png')).write_bytes(adb('exec-out', 'screencap', '-p'))


def has_music_service():
    return 'MusicService' in adb('shell', 'dumpsys', 'activity', 'services', PACKAGE).decode(errors='replace')


if os.environ.get('CI') != 'true' or adb('shell', 'getprop', 'ro.kernel.qemu').strip() != b'1':
    raise RuntimeError('This test requires a disposable CI Android emulator')

OUT.mkdir(exist_ok=True)
try:
    # Let the emulator settle before starting UIAutomator. Keep the launcher
    # alive for the Home/background step. Limit rendering on the software GPU.
    adb('shell', 'wm', 'size', '720x1600')
    adb('shell', 'wm', 'density', '280')
    adb('shell', 'settings', 'put', 'global', 'animator_duration_scale', '0')
    adb('shell', 'wm', 'dismiss-keyguard')
    time.sleep(5)
    adb('shell', 'input', 'keyevent', '82')

    adb('shell', 'appops', 'set', PACKAGE, 'SCHEDULE_EXACT_ALARM', 'allow')
    adb('shell', 'am', 'start', '-W', '-n', PACKAGE + '/.MainActivity')
    find('Tea time', scroll=False)
    tap('Начать чаепитие'); tap('Продолжить'); tap('Гайвань')
    tap('Начать чаепитие'); tap('Готово')
    tap('Без музыки'); snapshot('01-without-music')
    find('Осталось 10 секунд')
    tap('Настройки церемонии'); tap('+5 с')
    adb('shell', 'input', 'keyevent', '4')
    find('Осталось 15 секунд'); snapshot('01b-edited-duration')
    tap('Начать'); time.sleep(17)
    find('Чай готов.')
    assert not has_music_service(), 'Usual timer unexpectedly started music'
    snapshot('02-usual-completed')
    tap('Следующий пролив'); tap('С музыкой')
    find('Музыка после таймера'); snapshot('03-with-music')
    tap('Начать'); time.sleep(1)
    assert not has_music_service(), 'Music started during countdown'
    adb('shell', 'input', 'keyevent', '3')
    time.sleep(13)
    adb('shell', 'am', 'start', '-W', '-n', PACKAGE + '/.MainActivity')
    find('Чай готов.')
    playing = False
    for _ in range(24):
        sessions = adb('shell', 'dumpsys', 'media_session').decode(errors='replace')
        if has_music_service() and 'TeaSensei' in sessions and re.search(r'state=(?:PLAYING\()?3\b', sessions):
            playing = True
            break
        time.sleep(.5)
    assert playing, 'Completion did not start actual music playback'
    snapshot('04-musical-completed')
    tap('Остановить')
    for _ in range(20):
        if not has_music_service(): break
        time.sleep(.5)
    assert not has_music_service(), 'Stop button did not end completion music'
    find('Чай готов.')
    tap('Предыдущий пролив')
    find('Осталось 15 секунд')
    snapshot('04b-rewind-edited')
    tap('Начать'); time.sleep(17); find('Чай готов.')
    # Next also stops completion music without waiting for the new countdown.
    tap('Следующий пролив')
    for _ in range(20):
        if not has_music_service(): break
        time.sleep(.5)
    assert not has_music_service(), 'Timer music continued after next infusion'
    tap('Начать'); time.sleep(2)
    assert not has_music_service(), 'Timer music continued into the next countdown'
    tap('Настройки церемонии'); tap('Завершить чаепитие'); tap('Завершить')
    tap('Сохранить в дневник'); find('Дневник')
    snapshot('05-journal')
    adb('shell', 'am', 'force-stop', PACKAGE)
    adb('shell', 'am', 'start', '-W', '-n', PACKAGE + '/.MainActivity')
    find('Tea time', scroll=False); tap('Профиль')
    find('1 чаепитий · 0 чаёв в коллекции')
    snapshot('06-saved-after-restart')
    print('Timer music and journal smoke passed', flush=True)
finally:
    for args in [('wm','size','reset'), ('wm','density','reset'), ('settings','put','global','animator_duration_scale','1')]:
        adb('shell', *args)
    try:
        snapshot('last-frame')
        (OUT / 'logcat.txt').write_bytes(adb('logcat', '-d', '-t', '1500'))
        (OUT / 'audio-appops.txt').write_bytes(adb('shell', 'cmd', 'appops', 'get', PACKAGE, 'TAKE_AUDIO_FOCUS'))
        (OUT / 'media-session.txt').write_bytes(adb('shell', 'dumpsys', 'media_session'))
        (OUT / 'services.txt').write_bytes(adb('shell', 'dumpsys', 'activity', 'services', PACKAGE))
    except subprocess.SubprocessError:
        pass

