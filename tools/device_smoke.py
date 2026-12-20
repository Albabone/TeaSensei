"""ADB smoke scenario for a fresh test Android install. Never run on a user's existing data."""
import os, re, subprocess, time, pathlib, xml.etree.ElementTree as ET
OUT=pathlib.Path('device-smoke');OUT.mkdir(exist_ok=True)
PACKAGE='com.teasensei.app'
def adb(*args,timeout=35):
    return subprocess.check_output(['adb',*args],stderr=subprocess.STDOUT,timeout=timeout)
def snapshot(name):
    (OUT/(name+'.png')).write_bytes(adb('exec-out','screencap','-p'))
def tree():
    adb('shell','uiautomator','dump','/sdcard/teasensei-smoke.xml',timeout=25)
    return ET.fromstring(adb('shell','cat','/sdcard/teasensei-smoke.xml'))
def find(label,timeout=45):
    deadline=time.monotonic()+timeout
    while time.monotonic()<deadline:
        try:
            root=tree()
            for node in root.iter('node'):
                if node.get('text')==label or node.get('content-desc')==label:
                    return node
        except (ET.ParseError,subprocess.SubprocessError) as e:
            print('waiting for UI:',str(e)[:160],flush=True)
        time.sleep(1)
    raise RuntimeError('Missing '+label)
def tap(label):
    node=find(label); coords=[int(v) for v in re.findall(r'\d+',node.get('bounds',''))]
    if len(coords)!=4:raise RuntimeError('No click bounds '+label)
    x1,y1,x2,y2=coords;adb('shell','input','tap',str((x1+x2)//2),str((y1+y2)//2));time.sleep(.6)
    print('Tapped:',label,flush=True)
try:
    adb('shell','am','start','-W','-n',PACKAGE+'/.MainActivity')
    find('Время для чая.');snapshot('01-home')
    tap('Начать чаепитие')
    find('Выбери чай');snapshot('02-select-tea')
    tap('Продолжить');find('В чём заварим?');tap('Гайвань')
    find('Твой рецепт');snapshot('03-recipe')
    tap('Начать чаепитие')
    tap('Готово');find('Начать');snapshot('04-zen-gradient')
    tap('Настройки церемонии');tap('Tea Immersion');tap('Закрыть')
    find('Начать');snapshot('05-tea-immersion')
    tap('Настройки церемонии');tap('Zen Gradient');tap('Закрыть')
    find('Начать')
    adb('shell','dumpsys','gfxinfo',PACKAGE,'reset')
    tap('Начать')
    time.sleep(12)
    find('Чай готов.');snapshot('06-completed')
    tap('Следующий пролив');tap('Начать')
    adb('shell','input','keyevent','3');time.sleep(15)
    adb('shell','am','start','-W','-n',PACKAGE+'/.MainActivity')
    find('Чай готов.');snapshot('07-background-return')
    print('Smoke scenario passed',flush=True)
finally:
    for name,args in [('gfxinfo',['shell','dumpsys','gfxinfo',PACKAGE,'framestats']),('meminfo',['shell','dumpsys','meminfo',PACKAGE]),('logcat',['logcat','-d','-t','1500'])]:
        try:(OUT/(name+'.txt')).write_bytes(adb(*args))
        except subprocess.SubprocessError:pass
    try:snapshot('last-frame')
    except subprocess.SubprocessError:pass
