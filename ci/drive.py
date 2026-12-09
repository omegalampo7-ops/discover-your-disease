#!/usr/bin/env python3
"""Drive the app on the emulator through uiautomator and check what is really on screen."""
import subprocess, sys, time, re, os, xml.etree.ElementTree as ET

ADB = ['adb', 'shell']


def dump():
    for _ in range(6):
        subprocess.run(['adb', 'shell', 'uiautomator', 'dump', '/sdcard/ui.xml'],
                       capture_output=True, text=True)
        out = subprocess.run(['adb', 'shell', 'cat', '/sdcard/ui.xml'], capture_output=True, text=True).stdout
        if '<hierarchy' in out:
            return out
        time.sleep(1)
    return ''


def nodes(xml):
    out = []
    try:
        root = ET.fromstring(xml.strip())
    except Exception:
        return out
    for n in root.iter('node'):
        b = n.get('bounds') or ''
        m = re.match(r'\[(\d+),(\d+)\]\[(\d+),(\d+)\]', b)
        if not m:
            continue
        x1, y1, x2, y2 = map(int, m.groups())
        out.append({
            'text': n.get('text') or '',
            'desc': n.get('content-desc') or '',
            'cls': n.get('class') or '',
            'bounds': (x1, y1, x2, y2),
            'center': ((x1 + x2) // 2, (y1 + y2) // 2),
        })
    return out


def find(xml, needle, exact=False):
    for n in nodes(xml):
        t = n['text']
        if (t == needle) if exact else (needle in t):
            return n
    return None


def tap(x, y):
    subprocess.run(ADB + ['input', 'tap', str(x), str(y)], capture_output=True)
    time.sleep(1.2)


def tap_text(needle, exact=False, tries=8, label=None):
    for _ in range(tries):
        n = find(dump(), needle, exact)
        if n:
            print('tap %r at %s' % (needle, n['center']))
            tap(*n['center'])
            return True
        time.sleep(1)
    print('NOT FOUND on screen: %r' % (label or needle))
    return False


def shot(name):
    os.makedirs('shots', exist_ok=True)
    p = 'shots/%s.png' % name
    with open(p, 'wb') as f:
        f.write(subprocess.run(['adb', 'exec-out', 'screencap', '-p'], capture_output=True).stdout)
    print('shot', p, os.path.getsize(p), 'bytes')


def type_into_search(text):
    # the search box is the only EditText on the picker
    for n in nodes(dump()):
        if 'EditText' in n['cls']:
            tap(*n['center'])
            break
    subprocess.run(ADB + ['input', 'keyevent', 'KEYCODE_MOVE_END'], capture_output=True)
    for _ in range(24):
        subprocess.run(ADB + ['input', 'keyevent', 'KEYCODE_DEL'], capture_output=True)
    subprocess.run(ADB + ['input', 'text', text], capture_output=True)
    time.sleep(2)


def wait_for(needle, timeout=60):
    end = time.time() + timeout
    while time.time() < end:
        if find(dump(), needle):
            return True
        time.sleep(2)
    return False


def check(xml, needles, label):
    missing = [n for n in needles if not find(xml, n)]
    print('CHECK %-28s %s%s' % (label, 'OK' if not missing else 'MISSING ' + str(missing),
                                '' if not missing else ''))
    return not missing


failures = []
print('== launch')
subprocess.run(['adb', 'shell', 'pm', 'clear', 'com.lampo.discoverdisease'], capture_output=True)
subprocess.run(['adb', 'shell', 'am', 'start', '-W', '-n',
                'com.lampo.discoverdisease/.MainActivity'], capture_output=True)
time.sleep(6)
x = dump()
shot('01-first-run-disclaimer')
if not check(x, ['قبل ما تبدأ', 'مش بيشخّص', 'الإسعاف'], 'disclaimer on first run'):
    failures.append('disclaimer')

if not tap_text('فهمت'):
    failures.append('ack')
time.sleep(2)

if not wait_for('دوّر على العرض', 90):
    failures.append('index load')
shot('02-picker')

print('== pick fever')
type_into_search('fever')
shot('03-search-fever')
if not tap_text('سخونية'):
    failures.append('pick fever')
print('== pick cough')
type_into_search('cough')
if not tap_text('كحة'):
    failures.append('pick cough')
shot('04-two-selected')

if not tap_text('شوف الأمراض المحتملة'):
    failures.append('open results')
time.sleep(3)
x = dump()
shot('05-results')
if not check(x, ['الأمراض المحتملة', 'أعراض موجودة في المرض ده', 'مبني على', 'مش احتمال'], 'results screen'):
    failures.append('results text')

print('== back, then the emergency case')
subprocess.run(ADB + ['input', 'keyevent', 'KEYCODE_BACK'], capture_output=True)
time.sleep(2)
type_into_search('chest pain')
if not tap_text('وجع في الصدر'):
    failures.append('pick chest pain')
if not tap_text('شوف الأمراض المحتملة'):
    failures.append('open results 2')
time.sleep(3)
x = dump()
shot('06-emergency')
if not check(x, ['علامات خطر', 'اتصل بالإسعاف 123', 'الوقت عامل فرق'], 'emergency warning'):
    failures.append('emergency')

print('== open a disease detail')
if tap_text('المصدر: Orphanet') or tap_text('المصدر: OMIM'):
    time.sleep(2)
    x = dump()
    shot('07-detail')
    check(x, ['افتح المصدر الرسمي', 'MedlinePlus'], 'detail dialog')

print('== about screen')
subprocess.run(ADB + ['input', 'keyevent', 'KEYCODE_BACK'], capture_output=True)
time.sleep(1)
subprocess.run(ADB + ['input', 'keyevent', 'KEYCODE_BACK'], capture_output=True)
time.sleep(1)
if tap_text('عن التطبيق'):
    time.sleep(2)
    x = dump()
    shot('08-about')
    check(x, ['Human Phenotype Ontology', 'CC BY 4.0', 'نسخة الأونتولوجي'], 'about sources')

print('\nFAILURES:', failures if failures else 'none')
sys.exit(1 if failures else 0)
