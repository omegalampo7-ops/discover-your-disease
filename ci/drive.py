#!/usr/bin/env python3
"""Drive the app on the emulator through uiautomator and check what is really on screen.

Screenshots land in shots/. Exit code is not the evidence: every check prints the
text it actually found on the screen, and the screenshots are the proof.
"""
import subprocess, sys, time, re, os, struct, xml.etree.ElementTree as ET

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


def close_ime():
    """Dismiss the soft keyboard without leaving the screen (ESC closes the IME)."""
    subprocess.run(ADB + ['input', 'keyevent', '111'], capture_output=True)
    time.sleep(0.8)


def raw_screen():
    """screencap without -p: 16-byte header (w, h, format, colorspace) then RGBA pixels."""
    raw = subprocess.run(['adb', 'exec-out', 'screencap'], capture_output=True).stdout
    if len(raw) < 16:
        return None
    w, h, fmt, _cs = struct.unpack('<IIII', raw[:16])
    if fmt != 1 or w <= 0 or h <= 0:
        return None
    return w, h, raw[16:]


def primary_fraction_in_band(top_frac=0.86, bottom_frac=1.0):
    """Share of pixels in the bottom band that match the app's primary button colour."""
    sc = raw_screen()
    if not sc:
        return None
    w, h, data = sc
    target = (0x0E, 0x6E, 0x6C)
    y0, y1 = int(h * top_frac), int(h * bottom_frac)
    hit = tot = 0
    for y in range(y0, y1, 2):
        base = y * w * 4
        for x in range(0, w, 2):
            i = base + x * 4
            if i + 2 >= len(data):
                continue
            tot += 1
            if (abs(data[i] - target[0]) < 14 and abs(data[i + 1] - target[1]) < 14
                    and abs(data[i + 2] - target[2]) < 14):
                hit += 1
    return (hit / tot) if tot else None


def check_button_visible(label):
    frac = primary_fraction_in_band()
    ok = frac is not None and frac > 0.20
    print('CHECK %-34s %s (primary pixels in bottom band: %s)' %
          (label, 'OK' if ok else 'FAILED', 'n/a' if frac is None else round(frac, 3)))
    return ok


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
    close_ime()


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
if not check(x, ['قبل ما تبدأ', 'مش بيشخّص', '123'], 'disclaimer on first run'):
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
if not tap_text('سخونية / حرارة', exact=True):
    failures.append('pick fever')
type_into_search('cough')
if not tap_text('كحة', exact=True):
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
if not tap_text('وجع في الصدر', exact=True):
    failures.append('pick chest pain')
type_into_search('dyspnea')
if not tap_text('ضيق نفس', exact=True):
    failures.append('pick shortness of breath')
shot('06-two-red-flags-selected')
if not check_button_visible('primary button visible after picking'):
    failures.append('button hidden after picking')
if not open_results():
    failures.append('open emergency results')
time.sleep(4)
x = dump()
shot('07-emergency')
if not check(x, EMERGENCY + ['ألم الصدر', 'ضيق نفس'], 'emergency guidance shown'):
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
subprocess.run(['adb', 'shell', 'am', 'start', '-W', '-n', PKG + '/.MainActivity'], capture_output=True)
time.sleep(3)
type_into_search('zzzzqqqq')
x = dump()
shot('10-no-match')
if not check(x, ['مفيش تطابق في القاعدة', 'ده مش معناه إن مفيش مرض'], 'no-match state'):
    failures.append('no match')

print('== disease names in Arabic (search by the English term)')
type_into_search('alport')
x = dump()
shot('11-disease-names-arabic')
if not check(x, ['أمراض فيها', 'متلازمة آلبورت'], 'disease matches show Arabic names'):
    failures.append('arabic disease names')

print('== common conditions (2.x): kind label in the name-search dialog')
type_into_search('influenza')
x = dump()
shot('11b-common-condition')
if not check(x, ['أمراض فيها', 'إنفلونزا'], 'common condition found by name'):
    failures.append('common condition search')
if tap_text('إنفلونزا', exact=True):
    time.sleep(2)
    x = dump()
    shot('11c-common-condition-dialog')
    if not check(x, ['حالة شائعة', 'ويكيداتا'], 'dialog says حالة شائعة + ويكيداتا'):
        failures.append('common kind label')
    tap_text('تمام')
    time.sleep(1)
else:
    failures.append('tap common condition')

print('== support card (2.3): mental-health line next to the red-flag card')
subprocess.run(['adb', 'shell', 'am', 'start', '-W', '-n', PKG + '/.MainActivity'], capture_output=True)
time.sleep(4)
type_into_search('suicidal')
if tap_text('أفكار إيذاء النفس أو الانتحار', exact=True):
    if open_results():
        time.sleep(4)
        x = dump()
        shot('13-support-card')
        check(x, ['08008880700'], 'mental-health line present with the red-flag card')
        head = [n['text'] for n in nodes(x) if 'علامات خطر' in n['text'] or 'كلم حد' in n['text']]
        print('CARD HEADLINE:', head)
        back()
        time.sleep(2)
    else:
        failures.append('support card: results did not open')
else:
    failures.append('support card: could not pick suicidal ideation')

print('== about screen')
type_into_search('')
if tap_text('عن التطبيق'):
    time.sleep(2)
    x = dump()
    shot('12-about')
    seen = x
    check(x, ['عن التطبيق والمصادر', 'الفهرس'], 'about opened')
    for i in range(8):                      # الشاشة بتسكرول: نجمع النص الظاهر في كل خطوة
        subprocess.run(ADB + ['shell', 'input', 'swipe', '540', '1600', '540', '700', '300'], capture_output=True)
        time.sleep(1)
        seen += dump()
    shot('12b-about-bottom')
    check(seen, ['Human Phenotype Ontology', 'CC BY 4.0', 'حالات شائعة'], 'about sources (after scrolling)')

print('\nFAILURES:', failures if failures else 'none')
sys.exit(1 if failures else 0)
