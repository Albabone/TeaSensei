"""Fresh-install smoke test on a dedicated Android emulator. Never use on a user's device."""
import re, struct, subprocess, time, pathlib, xml.etree.ElementTree as ET
OUT=pathlib.Path('device-smoke');OUT.mkdir(exist_ok=True)
PACKAGE='com.teasensei.app'
def adb(*args,timeout=45):
    return subprocess.check_output(['adb',*args],stderr=subprocess.STDOUT,timeout=timeout)
def snapshot(name):
    (OUT/(name+'.png')).write_bytes(adb('exec-out','screencap','-p'))
def tree():
    adb('shell','uiautomator','dump','/sdcard/teasensei-smoke.xml',timeout=25)
    xml=adb('shell','cat','/sdcard/teasensei-smoke.xml')
    (OUT/'last-hierarchy.xml').write_bytes(xml)
    return ET.fromstring(xml)
def norm(label):return ' '.join((label or '').split())
def bounds(node):
    return [int(v) for v in re.findall(r'\d+',node.get('bounds',''))]
def node_tap(node):
    b=bounds(node)
    if len(b)!=4 or b[2]<=b[0] or b[3]<=b[1]:raise RuntimeError('Empty click bounds')
    adb('shell','input','tap',str((b[0]+b[2])//2),str((b[1]+b[3])//2));time.sleep(.65)
def launcher_dialog(root):
    # The stock emulator's Quickstep hung in the previous CI run. Close ONLY that system dialog.
    nodes=list(root.iter('node'))
    if any("Quickstep isn't responding" in (n.get('text') or '') for n in nodes):
        print('Dismissing emulator launcher ANR (not TeaSensei)',flush=True)
        for n in nodes:
            if norm(n.get('text'))=='Close app':
                node_tap(n);adb('shell','am','start','-W','-n',PACKAGE+'/.MainActivity');return True
    return False
def find(label,timeout=55):
    deadline=time.monotonic()+timeout
    target=norm(label)
    while time.monotonic()<deadline:
        try:
            root=tree()
            if launcher_dialog(root):continue
            for node in root.iter('node'):
                if target in (norm(node.get('text')),norm(node.get('content-desc'))):
                    b=bounds(node)
                    if len(b)==4 and b[2]>b[0] and b[3]>b[1]:return node
            # Compose may merge a clickable row's text and content description in accessibility.
            for node in root.iter('node'):
                if node.get('clickable')=='true' and target in norm(node.get('text')) and len(bounds(node))==4:return node
        except (ET.ParseError,subprocess.SubprocessError) as e:
            print('waiting for UI:',str(e)[:160],flush=True)
        time.sleep(1)
    raise RuntimeError('Missing '+label)
def tap(label,timeout=55):
    node_tap(find(label,timeout));print('Tapped:',label,flush=True)
def relaunch():
    adb('shell','am','force-stop',PACKAGE)
    adb('shell','am','start','-W','-n',PACKAGE+'/.MainActivity');time.sleep(2)
def swipe(up=True):
    # wm size reports the natural display orientation, even after rotation.
    # Use the visible scroll container, falling back to the current framebuffer.
    w,h=struct.unpack('>II',adb('exec-out','screencap','-p')[16:24])
    x0,y0,x1,y1=0,0,w,h
    for node in tree().iter('node'):
        b=bounds(node)
        if node.get('scrollable')=='true' and len(b)==4 and b[2]>b[0] and b[3]>b[1]:
            x0,y0,x1,y1=b;break
    x=(x0+x1)//2
    top=y0+int((y1-y0)*.20);bottom=y0+int((y1-y0)*.80)
    start,end=(bottom,top) if up else (top,bottom)
    adb('shell','input','swipe',str(x),str(start),str(x),str(end),'350');time.sleep(.7)
def reachable(label):
    for _ in range(7):
        try:return find(label,timeout=5)
        except RuntimeError:swipe()
    raise RuntimeError('Cannot reach '+label)
def check_home(name,active=False):
    find('Tea time');snapshot(name)
    reachable('Продолжить церемонию' if active else 'Начать чаепитие')
    reachable('Новое чаепитие')
    reachable('Последний рецепт')
    print('Home verified:',name,flush=True)
def try_overlay(name):
    overlays=adb('shell','cmd','overlay','list').decode()
    if name not in overlays:
        print('Navigation overlay unavailable:',name,flush=True);return False
    adb('shell','cmd','overlay','enable-exclusive','--category',name);time.sleep(2);return True
try:
    adb('shell','input','keyevent','82')
    # Avoid a Quickstep ANR during provisioning on CI; this is a fresh disposable emulator.
    adb('shell','am','force-stop','com.android.launcher3')
    relaunch()
    check_home('01-home')
    tap('Чай');find('Каталог чая');tap('Домой');find('Tea time')
    tap('Профиль');find('Твоя чайная');tap('Домой');find('Tea time')
    # A compact device with large text; the layout may scroll but both actions remain reachable.
    adb('shell','wm','size','720x1280');adb('shell','wm','density','300')
    adb('shell','settings','put','system','font_scale','1.35')
    relaunch();check_home('02-compact-large-text')
    adb('shell','wm','user-rotation','lock','1');time.sleep(2)
    relaunch();check_home('03-landscape')
    adb('shell','wm','user-rotation','lock','0')
    adb('shell','wm','size','reset');adb('shell','wm','density','reset')
    adb('shell','settings','put','system','font_scale','1.0')
    if try_overlay('com.android.internal.systemui.navbar.gestural'):
        relaunch();check_home('04-gesture-nav')
        try_overlay('com.android.internal.systemui.navbar.threebutton')
    relaunch();find('Tea time')
    node_tap(reachable('Новое чаепитие'));find('Выбери чай')
    adb('shell','input','keyevent','4');find('Tea time')
    tap('Начать чаепитие');find('Выбери чай');snapshot('05-select-tea')
    tap('Продолжить');find('В чём заварим?');tap('Гайвань')
    find('Твой рецепт');snapshot('06-recipe')
    tap('Настроить')
    node_tap(reachable('4 проливов'));snapshot('06a-adaptive-four')
    node_tap(reachable('Готово'))
    tap('Начать чаепитие');tap('Готово');find('Начать')
    find('Пролив 1 из 4')
    snapshot('07-zen-gradient')
    tap('Назад');find('Tea time');check_home('08-active-home',active=True)
    # Scroll to the resume action if the recipe check moved us down.
    for _ in range(4):
        try:find('Продолжить церемонию',timeout=4);break
        except RuntimeError:swipe(False)
    tap('Продолжить церемонию');find('Начать')
    tap('Настройки церемонии');tap('Tea Immersion');tap('Закрыть')
    find('Начать');snapshot('09-tea-immersion')
    tap('Настройки церемонии');tap('Zen Gradient');tap('Закрыть')
    find('Начать')
    adb('shell','dumpsys','gfxinfo',PACKAGE,'reset')
    tap('Начать');time.sleep(12)
    find('Чай готов.');snapshot('10-completed')
    tap('Следующий пролив');tap('Начать')
    adb('shell','input','keyevent','3');time.sleep(15)
    adb('shell','am','start','-W','-n',PACKAGE+'/.MainActivity')
    find('Чай готов.');snapshot('11-background-return')
    time.sleep(3)
    node_tap(reachable('Предыдущий пролив'))
    find('Пролив 1 из 4');find('Начать');snapshot('12-previous-pour')
    print('Smoke scenario passed',flush=True)
finally:
    for name,args in [('gfxinfo',['shell','dumpsys','gfxinfo',PACKAGE,'framestats']),('meminfo',['shell','dumpsys','meminfo',PACKAGE]),('logcat',['logcat','-d','-t','1500'])]:
        try:(OUT/(name+'.txt')).write_bytes(adb(*args))
        except subprocess.SubprocessError:pass
    try:snapshot('last-frame')
    except subprocess.SubprocessError:pass
