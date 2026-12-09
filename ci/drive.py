#!/usr/bin/env python3
"""Drive the app on the emulator through uiautomator and check what is really on screen.

Screenshots land in shots/. Exit code is not the evidence: every check prints the
text it actually found on the screen, and the screenshots are the proof.
"""
import subprocess, sys, time, re, os, xml.etree.ElementTree as ET

ADB = ['adb', 'shell']
PKG = 'com.lampo.discoverdisease'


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


def input_text(text):
    """adb `input text` drops spaces, so type word by word with KEYCODE_SPACE between."""
    for i, part in enumerate(text.split(' ')):
        if not part:
            continue
        if i:
            subprocess.run(ADB + ['input', 'keyevent', '62'], capture_output=True)
            time.sleep(0.2)
        subprocess.run(ADB + ['input', 'text', part], capture_output=True)


def open_results():
    """Tap the primary button, closing the keyboard first if it is covering it."""
    if find(dump(), CTA):
        return tap_text(CTA, tries=3)
    subprocess.run(ADB + ['input', 'keyevent', 'KEYCODE_BACK'], capture_output=True)
    time.sleep(1.5)
    if find(dump(), CTA):
        return tap_text(CTA, tries=3)
    subprocess.run(['adb', 'shell', 'am', 'start', '-W', '-n', PKG + '/.MainActivity'], capture_output=True)
    time.sleep(3)
    return tap_text(CTA, tries=6)


def type_into_search(text):
    # the search box is the only EditText on the picker
    for n in nodes(dump()):
        if 'EditText' in n['cls']:
            tap(*n['center'])
            break
    subprocess.run(ADB + ['input', 'keyevent', 'KEYCODE_MOVE_END'], capture_output=True)
    for _ in range(28):
        subprocess.run(ADB + ['input', 'keyevent', 'KEYCODE_DEL'], capture_output=True)
    input_text(text)
    time.sleep(2)


def wait_for(needle, timeout=90):
    end = time.time() + timeout
    while time.time() < end:
        if find(dump(), needle):
            return True
        time.sleep(2)
    return False


def check(xml, needles, label):
    missing = [n for n in needles if not find(xml, n)]
    print('CHECK %-34s %s' % (label, 'OK' if not missing else 'MISSING ' + str(missing)))
    return not missing


def back():
    subprocess.run(ADB + ['input', 'keyevent', 'KEYCODE_BACK'], capture_output=True)
    time.sleep(2)


CTA = 'شوف الأمراض اللي فيها نفس أعراضك'
EMERGENCY = ['علامات خطر', 'رقم الإسعاف في مصر: 123', 'اتصل بالإسعاف 123']
RESULTS = ['أمراض مرتبطة بأعراضك',
           'مطابقة أو عدم مطابقة مش معناها إثبات أو نفي لأي مرض. ده مرجع تعليمي مش تشخيص.',
           'الفهرس ده بيوصف ارتباطات مسجّلة',
           'مرتبة أبجدياً',
           'أعراض موجودة في المرض ده']

failures = []
print('== launch')
subprocess.run(['adb', 'shell', 'pm', 'clear', PKG], capture_output=True)
subprocess.run(['adb', 'shell', 'am', 'start', '-W', '-n', PKG + '/.MainActivity'], capture_output=True)
time.sleep(6)
x = dump()
shot('01-first-run-disclaimer')
if not check(x, ['قبل ما تبدأ', 'مش بيشخّص', 'مطابقة أو عدم مطابقة', '123'], 'disclaimer on first run'):
    failures.append('disclaimer')

if not tap_text('فهمت'):
    failures.append('ack')
time.sleep(2)

if not wait_for('دوّر على العرض', 120):
    failures.append('index load')
shot('02-picker')

print('== normal symptoms: fever + cough')
type_into_search('fever')
shot('03-search-fever')
if not tap_text('سخونية'):
    failures.append('pick fever')
type_into_search('cough')
if not tap_text('كحة'):
    failures.append('pick cough')
shot('04-two-selected')

if not open_results():
    failures.append('open results')
time.sleep(4)
x = dump()
shot('05-results')
if not check(x, RESULTS, 'results screen framing'):
    failures.append('results text')
if find(x, '%'):
    print('CHECK percentage on screen                      MISSING expected (a % is still shown)')
    failures.append('percent visible')
else:
    print('CHECK no percentage / no score on screen        OK')

print('== mandatory scenario: chest pain + dyspnea (the search box matches the English HPO term)')
back()
type_into_search('chest pain')
if not tap_text('وجع في الصدر'):
    failures.append('pick chest pain')
type_into_search('dyspnea')
if not tap_text('ضيق نفس'):
    failures.append('pick shortness of breath')
shot('06-two-red-flags-selected')
if not check(dump(), [CTA], 'primary button visible after picking'):
    failures.append('button hidden after picking')
if not open_results():
    failures.append('open emergency results')
time.sleep(4)
x = dump()
shot('07-emergency')
if not check(x, EMERGENCY + ['ألم في الصدر', 'ضيق نفس'], 'emergency guidance shown'):
    failures.append('emergency')

print('== repeat after back and coming back to the app')
back()
subprocess.run(['adb', 'shell', 'am', 'start', '-W', '-n', PKG + '/.MainActivity'], capture_output=True)
time.sleep(3)
if not open_results():
    failures.append('open emergency results again')
time.sleep(4)
x = dump()
shot('08-emergency-after-back')
if not check(x, EMERGENCY, 'emergency still first after re-entry'):
    failures.append('emergency repeat')

print('== open a disease detail from the results')
if tap_text('المصدر: Orphanet') or tap_text('المصدر: OMIM'):
    time.sleep(2)
    x = dump()
    shot('09-detail')
    check(x, ['افتح المصدر الرسمي', 'MedlinePlus'], 'detail dialog')

print('== a search that matches nothing')
back()
type_into_search('zzzzqqqq')
x = dump()
shot('10-no-match')
if not check(x, ['مفيش تطابق في القاعدة', 'ده مش معناه إن مفيش مرض'], 'no-match state'):
    failures.append('no match')

print('== about screen')
type_into_search('')
if tap_text('عن التطبيق'):
    time.sleep(2)
    x = dump()
    shot('11-about')
    check(x, ['Human Phenotype Ontology', 'CC BY 4.0', 'نسخة الأونتولوجي'], 'about sources')

print('\nFAILURES:', failures if failures else 'none')
sys.exit(1 if failures else 0)
