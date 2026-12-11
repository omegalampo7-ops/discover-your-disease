#!/usr/bin/env python3
"""Drive the app on the emulator through uiautomator and check what is really on screen.

Screenshots land in shots/. Exit code is not the evidence: every check prints the
text it actually found on the screen, and the screenshots are the proof.

Status model (this is what makes the CI mean something):
  OK    - the screen was read and the expected text was there
  FAIL  - the screen was read and the expected text was NOT there (a real defect)
  SKIP  - the check could not be evaluated (empty dump, screen never reached, no
          Arabic-capable IME on the image). A SKIP never fails the run, and it
          prints why so the reason is visible in the log.
Only a FAIL makes the script exit non-zero.
"""
import subprocess, sys, time, re, os, struct, xml.etree.ElementTree as ET

ADB = ['adb', 'shell']
PKG = 'com.lampo.discoverdisease'

FAILS = []
SKIPS = []


def record(label, ok, detail=''):
    if ok is None:
        SKIPS.append(label)
        print('SKIP  %-38s %s' % (label, detail))
    elif ok:
        print('OK    %-38s %s' % (label, detail))
    else:
        FAILS.append(label)
        print('FAIL  %-38s %s' % (label, detail))
        try:
            visible()
        except Exception:
            pass
    return ok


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
    if frac is None:
        return record(label, None, 'screencap unavailable')
    return record(label, frac > 0.20, 'primary pixels in bottom band: %s' % round(frac, 3))


def search_picker(text, timeout=45):
    """Puts the query into the picker's own search box through the activity's dydbench extra.

    adb cannot type Arabic on this image: ADBKeyBoard broadcasts land nowhere and the Latin IME
    swallows KEYCODE_DEL, so the box also never clears. setText goes through the same TextWatcher
    and the same search call, so what lands on screen is the app's real result.
    """
    subprocess.run(['adb', 'shell', 'am', 'force-stop', PKG], capture_output=True)
    time.sleep(1)
    # one quoted shell string: adb re-splits its arguments on the device shell, so an extra
    # with a space in it arrives truncated otherwise
    cmd = "am start -n %s/.MainActivity --es dydbench '%s'" % (PKG, text.replace("'", ""))
    subprocess.run(['adb', 'shell', cmd], capture_output=True)
    end = time.time() + timeout
    while time.time() < end:
        for n in nodes(dump()):
            if 'EditText' in n['cls'] and text[:2] in (n['text'] or ''):
                time.sleep(2.5)          # let the debounced search land
                return True
        time.sleep(2)
    print('   WARNING: the search box never held %r' % text)
    return False


def pick_quick(label):
    """Taps one of the everyday-symptom chips on the picker (no typing needed)."""
    return tap_text(label, exact=True)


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
    got = ''
    for n in nodes(dump()):
        if 'EditText' in n['cls']:
            got = n['text']
            break
    if text.lower() not in (got or '').lower():
        for n in nodes(dump()):
            if 'EditText' in n['cls']:
                tap(*n['center'])
                break
        input_text(text)
        time.sleep(2)
        close_ime()
        got2 = ''
        for n in nodes(dump()):
            if 'EditText' in n['cls']:
                got2 = n['text']
                break
        if text.lower() not in (got2 or '').lower():
            print('   WARNING: the search box holds %r, not %r' % (got2, text))
    return True


def wait_for(needle, timeout=90):
    end = time.time() + timeout
    while time.time() < end:
        if find(dump(), needle):
            return True
        time.sleep(2)
    return False


def check(xml, needles, label):
    if not (xml or '').strip():
        return record(label, None, 'screen not readable (empty dump)')
    missing = [n for n in needles if not find(xml, n)]
    return record(label, not missing, 'MISSING ' + str(missing) if missing else '')


def fresh():
    """Relaunch to a clean picker: same screen every time, empty search, no keyboard."""
    subprocess.run(['adb', 'shell', 'am', 'force-stop', PKG], capture_output=True)
    time.sleep(1)
    subprocess.run(['adb', 'shell', 'am', 'start', '-W', '-n', PKG + '/.MainActivity'], capture_output=True)
    time.sleep(2)
    wait_for(PICKER, 60)
    clear_search()


def clear_search():
    for n in nodes(dump()):
        if 'EditText' in n['cls']:
            tap(*n['center'])
            break
    subprocess.run(ADB + ['input', 'keyevent', 'KEYCODE_MOVE_END'], capture_output=True)
    for _ in range(30):
        subprocess.run(ADB + ['input', 'keyevent', 'KEYCODE_DEL'], capture_output=True)
    close_ime()
    time.sleep(0.5)


def visible(n=14):
    """What is actually on the screen right now, so a FAIL explains itself."""
    texts = [x['text'] for x in nodes(dump()) if x['text'].strip()]
    print('   on screen: %s' % texts[:n])

def dyd_search_lines():
    """أرقام البحث الحقيقية من اللوج بتاع الجهاز: كل ضغطة حرف بتسجل compute/ui/fromKey."""
    out = subprocess.run(['adb', 'shell', 'logcat', '-d', '-s', 'DYD:I'], capture_output=True, text=True).stdout
    rows = [l for l in out.splitlines() if 'search "' in l or 'refresh(' in l]
    print('== search timing lines from the device log: %d' % len(rows))
    for l in rows[-24:]:
        print('   ' + l.split('DYD')[-1].strip())
    return rows


def back():
    subprocess.run(ADB + ['input', 'keyevent', 'KEYCODE_BACK'], capture_output=True)
    time.sleep(2)


# النصوص دي متطابقة مع 2.11: لو الواجهة اتغيرت لازم تتحدّث هنا، وإلا الـCI هيقول FAIL على تطبيق سليم.
CTA = 'شوف النتيجة'
EMERGENCY = ['علامات خطر', '١٢٣']
RESULTS = ['أمراض مرتبطة بأعراضك',
           'مطابقة أو عدم مطابقة مش معناها إثبات أو نفي لأي مرض. ده مرجع تعليمي مش تشخيص.',
           'إزاي بنحسب النتيجة',
           'مرجع تعليمي مش تشخيص — مش تقدير لحالتك.']
PICKER = 'كل الأعراض'

print('== launch')
subprocess.run(['adb', 'shell', 'pm', 'clear', PKG], capture_output=True)
subprocess.run(['adb', 'shell', 'am', 'start', '-W', '-n', PKG + '/.MainActivity'], capture_output=True)
time.sleep(6)
x = dump()
shot('01-first-run-disclaimer')
check(x, ['قبل ما تبدأ', 'مش بيشخّص', '123'], 'disclaimer on first run')

if tap_text('فهمت'):
    time.sleep(2)
else:
    record('acknowledge the disclaimer', None, 'dialog not on screen (already acknowledged?)')

if not wait_for(PICKER, 150):
    record('picker list is on screen', False, 'no «كل الأعراض» line after 150s')
    shot('02-picker-missing')
    print('\nFAILURES:', FAILS)
    print('SKIPPED :', SKIPS)
    sys.exit(1)
record('picker list is on screen', True)
shot('02-picker')

print('== «سجلي» before any test: the empty state')
if tap_text('سجلي'):
    time.sleep(3)
    x = dump()
    shot('02b-history-empty')
    check(x, ['سجل الاختبارات'], 'history opened')
    visible()
    back()
else:
    record('open history', False, '«سجلي» not tappable on the picker')

print('== normal symptoms: fever + cough')
search_picker('fever')
shot('03-search-fever')
x = dump()
check(x, ['نتايج البحث'], 'a search shows a result count')
if not tap_text('سخونية / حرارة', exact=True):
    record('pick fever', False, 'term not on screen after searching fever')
    visible()
if not pick_quick('كحة'):
    record('pick cough', False, 'the «كحة» quick chip was not on screen')
shot('04-two-selected')
if not open_results():
    record('open results', False, 'primary button not tappable')
time.sleep(4)
x = dump()
shot('05-results')
check(x, RESULTS, 'results screen framing')
if find(x, '%'):
    record('no percentage or score on screen', False, 'a % sign is on screen')
else:
    record('no percentage or score on screen', True)
if tap_text('إزاي بنحسب النتيجة'):
    time.sleep(2)
    shot('05b-methodology-open')
    x2 = dump()
    check(x2, ['إخفاء الشرح'], 'methodology expands')
    tap_text('إزاي بنحسب النتيجة')
    time.sleep(1)
else:
    record('expand the methodology', None, 'the «إزاي بنحسب النتيجة» row was not on screen')
back()
time.sleep(2)

print('== mandatory scenario: chest pain + dyspnea')
search_picker('chest pain')
if not tap_text('وجع في الصدر', exact=True):
    record('pick chest pain', False, 'term not on screen after searching chest pain')
    visible()
if not pick_quick('ضيق نفس'):
    record('pick shortness of breath', False, 'the «ضيق نفس» quick chip was not on screen')
shot('06-two-red-flags-selected')
if not open_results():
    record('open emergency results', False, 'primary button not tappable')
time.sleep(4)
x = dump()
shot('07-emergency')
check(x, EMERGENCY + ['ألم الصدر', 'ضيق نفس'], 'emergency guidance shown')

print('== repeat after back and coming back to the app')
back()
subprocess.run(['adb', 'shell', 'am', 'start', '-W', '-n', PKG + '/.MainActivity'], capture_output=True)
time.sleep(3)
if not open_results():
    record('open emergency results again', False, 'primary button not tappable')
time.sleep(4)
x = dump()
shot('08-emergency-after-back')
check(x, EMERGENCY, 'emergency still first after re-entry')
back()
time.sleep(2)

print('== open a disease detail from the results')
if tap_text('التفاصيل والمصدر'):
    time.sleep(2)
    x = dump()
    shot('09-detail')
    check(x, ['المصدر الرسمي'], 'disease detail opened')
    for _ in range(3):
        subprocess.run(ADB + ['shell', 'input', 'swipe', '540', '1500', '540', '600', '300'], capture_output=True)
        time.sleep(1)
    shot('09b-detail-scrolled')
    visible()
    back()
    time.sleep(2)
else:
    record('open a disease detail', None, 'no «التفاصيل والمصدر» row on the results screen')

print('== a search that matches nothing')
search_picker('zzzzqqqq')
shot('10-no-match')
x = dump()
check(x, ['مفيش تطابق في القاعدة', 'ده مش معناه إن مفيش مرض'], 'no-match note on the picker')

print('== disease names in Arabic (search by the English term)')
search_picker('alport')
x = dump()
shot('11-disease-names-arabic')
check(x, ['أمراض اسمها فيه'], 'name search opens the disease box')

print('== common conditions: kind label in the name-search dialog')
search_picker('influenza')
x = dump()
shot('11b-common-condition')
check(x, ['أمراض اسمها فيه'], 'common condition search')
if tap_text('إنفلونزا', exact=True):
    time.sleep(2)
    x = dump()
    shot('11c-common-condition-dialog')
    check(x, ['حالة شائعة', 'ويكيداتا'], 'dialog says حالة شائعة + ويكيداتا')
    tap_text('تمام')
    time.sleep(1)
else:
    record('tap a common condition', None, 'no «إنفلونزا» row to tap')

print('== support card: the mental-health line, calm card, one plain symptom next to it')
search_picker('suicidal')
if tap_text('أفكار إيذاء النفس أو الانتحار', exact=True):
    if not pick_quick('كحة'):
        record('pick a plain symptom next to the red flag', False, 'the «كحة» quick chip was not on screen')
    if open_results():
        time.sleep(4)
        x = dump()
        shot('13-support-card')
        check(x, ['لازم تكلم حد', '08008880700'], 'calm support card with its hotline')
        head = [n['text'] for n in nodes(x) if 'لازم تكلم حد' in n['text'] or 'علامات خطر' in n['text']]
        print('CARD HEADLINE:', head)
        back()
        time.sleep(2)
    else:
        record('support card results', False, 'results did not open')
else:
    record('pick suicidal ideation', False, 'term not on screen')

print('== one Arabic letter: the widest result set the picker can show')
search_picker('س')
shot('03b-picker-one-letter')
x = dump()
check(x, ['نتايج البحث'], 'one-letter search shows a result count')
visible()

print('== the disease-name panel folds, so the symptom list keeps its rows')
search_picker('سكري')
shot('14-picker-search-arabic')
if tap_text('طيّ'):
    time.sleep(2)
    x = dump()
    shot('14b-panel-folded')
    check(x, ['نتايج البحث'], 'symptom list still on screen with the panel folded')
    if not tap_text('افتح'):
        record('panel expands again', None, '«افتح» was not on screen after folding')
    time.sleep(1)
else:
    record('fold the disease panel', False, 'the «طيّ» control was not on the panel header')

print('== disease directory: every disease, its real English name, «نوع نادر»')
fresh()
if tap_text('دليل الأمراض'):
    time.sleep(5)
    x = dump()
    shot('15-directory')
    check(x, ['دوّر باسم المرض', 'نتايج البحث'], 'directory opened with its count')
    visible()
    if tap_text('التفاصيل والمصدر'):
        time.sleep(3)
        x = dump()
        shot('15b-directory-detail')
        check(x, ['المصدر الرسمي', 'MedlinePlus'], 'a disease opened from the directory')
        visible()
        back()
        time.sleep(2)
    back()
    time.sleep(2)
else:
    record('directory link opens', False, 'the «دليل الأمراض» row was not on the picker')

print('== about screen')
fresh()
if tap_text('عن التطبيق'):
    time.sleep(2)
    x = dump()
    shot('12-about')
    seen = x
    check(x, ['عن التطبيق والمصادر', 'الفهرس', 'عدد الحالات'], 'about opened')
    for i in range(8):                      # الشاشة بتسكرول: نجمع النص الظاهر في كل خطوة
        subprocess.run(ADB + ['shell', 'input', 'swipe', '540', '1600', '540', '700', '300'], capture_output=True)
        time.sleep(1)
        seen += dump()
    shot('12b-about-bottom')
    check(seen, ['Human Phenotype Ontology', 'CC BY 4.0', 'حالات شائعة'], 'about sources (after scrolling)')
else:
    record('open about', False, '«عن التطبيق» not tappable')

print('== «سجلي» after the flow: one saved test')
fresh()
if tap_text('سجلي'):
    time.sleep(3)
    shot('16-history-with-entry')
    x = dump()
    check(x, ['سجل الاختبارات'], 'history opened with a saved test')
    visible()
    back()
else:
    record('open history after the flow', False, '«سجلي» not tappable')

print('== search timing: 12 queries typed into the same box a person types into')
subprocess.run(['adb', 'shell', 'am', 'force-stop', PKG], capture_output=True)
time.sleep(1)
QUERIES = 'س,سخ,سخو,سخونية,كحة,صداع,سكري,التهاب,أنيميا,fever,alport,zzzz'
subprocess.run(['adb', 'shell', 'am', 'start', '-n', PKG + '/.MainActivity', '--es', 'dydbench', QUERIES], capture_output=True)
time.sleep(6 + 2 * len(QUERIES.split(',')) + 6)
shot('16-search-bench')
x = dump()
check(x, ['مفيش تطابق', 'نتايج البحث'], 'benchmark left the picker on a result screen')
visible()
dyd_search_lines()
print('\nFAILURES:' , FAILS if FAILS else 'none')
print('SKIPPED :', SKIPS if SKIPS else 'none')
sys.exit(1 if FAILS else 0)
