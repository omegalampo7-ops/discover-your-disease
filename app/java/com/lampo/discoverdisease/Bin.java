package com.lampo.discoverdisease;

import android.content.Context;
import android.content.res.AssetFileDescriptor;

import java.io.File;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.io.OutputStream;
import java.io.RandomAccessFile;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.channels.FileChannel;

/**
 * قراءة الفهرس الثنائي من جوه الـAPK بالبايت — من غير نسخ ولا فك ضغط ولا بناء وقت التشغيل.
 * الملف متخزّن غير مضغوط، فبناخد مكانه جوه الـAPK ونقرا منه الشرايح اللي محتاجينها بس.
 */
public class Bin {

    public static final int S_PARENT = 0, S_CAT = 1, S_NDIS = 2, S_FLAGS = 3,
            S_NAME_OFF = 4, S_NAME = 5, S_EN_OFF = 6, S_EN = 7,
            S_NORM_OFF = 8, S_NORM = 9, S_TSTART = 10, S_TDIS = 11, S_TFREQ = 12,
            S_DSTART = 13, S_DTERM = 14, S_DFREQ = 15,
            S_DNAME_OFF = 16, S_DNAME = 17, S_DAR_OFF = 18, S_DAR = 19,
            S_DEXT_OFF = 20, S_DEXT = 21, S_DSRC_OFF = 22, S_DSRC = 23,
            S_DN = 24, S_DKIND = 25, S_DNORM_OFF = 26, S_DNORM = 27,
            S_CAT_ID = 28, S_CAT_N = 29, S_CAT_AR = 30, S_CAT_EN = 31, S_CAT_BLOB = 32,
            S_RED_TERM = 33, S_RED_NOTE = 34, S_RED_BLOB = 35,
            S_META_K = 36, S_META_V = 37, S_META_BLOB = 38, S_ORDER = 39, S_TORDER = 40;

    private static final int NSEC = 48;
    private static final int MAGIC = 0x44594431;

    private RandomAccessFile raf;
    private FileChannel ch;
    private long base;
    private final int[] secOff = new int[NSEC];
    private final int[] secLen = new int[NSEC];
    public int nTerms, nDis, nAnn, nRows, nCats, nRed, nMeta;
    private final byte[][] blobCache = new byte[NSEC][];

    public Bin(Context ctx, String asset) throws Exception {
        File apk = new File(ctx.getPackageCodePath());
        boolean copied = false;
        try {
            AssetFileDescriptor fd = ctx.getAssets().openFd(asset);
            base = fd.getStartOffset();
            fd.close();
            raf = new RandomAccessFile(apk, "r");
        } catch (Throwable t) {
            // الأصل مضغوط جوه الـAPK (مش المفروض): ننسخه مرة واحدة ونقرا من الملف
            File f = new File(ctx.getFilesDir(), asset);
            if (!f.exists() || f.length() == 0) {
                InputStream in = ctx.getAssets().open(asset);
                OutputStream os = new FileOutputStream(f);
                byte[] buf = new byte[1 << 16];
                int r;
                while ((r = in.read(buf)) > 0) os.write(buf, 0, r);
                os.close();
                in.close();
            }
            base = 0;
            raf = new RandomAccessFile(f, "r");
            copied = true;
        }
        ch = raf.getChannel();
        ByteBuffer h = ByteBuffer.wrap(read(0, 36)).order(ByteOrder.LITTLE_ENDIAN);
        if (h.getInt() != MAGIC) throw new Exception("فهرس غير معروف");
        h.getInt();  // version
        nTerms = h.getInt();
        nDis = h.getInt();
        nAnn = h.getInt();
        nRows = h.getInt();
        nCats = h.getInt();
        nRed = h.getInt();
        nMeta = h.getInt();
        ByteBuffer tab = ByteBuffer.wrap(read(36, NSEC * 8)).order(ByteOrder.LITTLE_ENDIAN);
        for (int i = 0; i < NSEC; i++) {
            secOff[i] = tab.getInt();
            secLen[i] = tab.getInt();
        }
        if (copied) {
            // الملف المنسوخ مش محتاج يقعد في الـcache أكتر من اللازم
            raf.close();
            raf = new RandomAccessFile(new File(ctx.getFilesDir(), asset), "r");
            ch = raf.getChannel();
        }
    }

    private byte[] read(long off, int len) throws Exception {
        byte[] out = new byte[len];
        ByteBuffer bb = ByteBuffer.wrap(out);
        long pos = base + off;
        int got = 0;
        while (got < len) {
            int n = ch.read(bb, pos + got);
            if (n <= 0) break;
            got += n;
        }
        return out;
    }

    public int[] ints(int sec, int count) throws Exception {
        return ints(sec, 0, count);
    }

    public int[] ints(int sec, int index, int count) throws Exception {
        byte[] b = read(secOff[sec] + index * 4L, count * 4);
        int[] out = new int[count];
        ByteBuffer bb = ByteBuffer.wrap(b).order(ByteOrder.LITTLE_ENDIAN);
        for (int i = 0; i < count; i++) out[i] = bb.getInt();
        return out;
    }

    /** أرقام 16-بت (مرتّبة بالبايت الصغير) — الجداول اللي بتشاور على الأمراض والأعراض. */
    public int[] ushorts(int sec, int index, int count) throws Exception {
        byte[] b = read(secOff[sec] + index * 2L, count * 2);
        int[] out = new int[count];
        for (int i = 0; i < count; i++) {
            out[i] = (b[i * 2] & 0xff) | ((b[i * 2 + 1] & 0xff) << 8);
        }
        return out;
    }

    /** بايتات بإشارة (تكرار العرض 0..100). */
    public int[] int8s(int sec, int index, int count) throws Exception {
        byte[] b = read(secOff[sec] + index, count);
        int[] out = new int[count];
        for (int i = 0; i < count; i++) out[i] = b[i];
        return out;
    }

    public byte[] bytes(int sec, int index, int count) throws Exception {
        return read(secOff[sec] + index, count);
    }

    /** الشريحة كاملة من قسم (نستخدمها للمقاطع الصغيرة زي cats و red). */
    public byte[] section(int sec) throws Exception {
        return read(secOff[sec], secLen[sec]);
    }

    public int sectionLen(int sec) { return secLen[sec]; }

    /** text at a byte offset inside a text section (NUL terminated UTF-8). */
    public String str(int sec, int off) throws Exception {
        if (off < 0) return null;
        byte[] blob = blobCache[sec];
        if (blob != null) return slice(blob, off);
        return strSlow(sec, off);
    }

    private static String slice(byte[] blob, int off) throws Exception {
        if (off < 0 || off >= blob.length) return "";
        int end = off;
        while (end < blob.length && blob[end] != 0) end++;
        return new String(blob, off, end - off, "UTF-8");
    }

    private String strSlow(int sec, int off) throws Exception {
        int avail = secLen[sec] - off;
        if (avail <= 0) return "";
        int want = Math.min(avail, 512);
        byte[] b = read(secOff[sec] + off, want);
        int n = 0;
        while (n < b.length && b[n] != 0) n++;
        if (n == b.length && avail > want) {
            want = Math.min(avail, 4096);
            b = read(secOff[sec] + off, want);
            n = 0;
            while (n < b.length && b[n] != 0) n++;
        }
        return new String(b, 0, n, "UTF-8");
    }

    /** Load a whole section once and keep it, so search and the directory are instant. */
    public byte[] loadBlob(int sec) throws Exception {
        byte[] blob = blobCache[sec];
        if (blob != null) return blob;
        synchronized (blobCache) {
            blob = blobCache[sec];
            if (blob != null) return blob;
            blob = section(sec);
            blobCache[sec] = blob;
            return blob;
        }
    }

    /** الشريحة لو متحمّلة، من غير ما نقراها. */
    public byte[] blob(int sec) { return blobCache[sec]; }

    /** قراية أرقام 16-بت من شريحة متحمّلة في الذاكرة. */
    public static int[] ushortsOf(byte[] b, int index, int count) {
        int[] out = new int[count];
        int o = index * 2;
        for (int i = 0; i < count; i++) out[i] = (b[o + i * 2] & 0xff) | ((b[o + i * 2 + 1] & 0xff) << 8);
        return out;
    }

    public static int[] int8sOf(byte[] b, int index, int count) {
        int[] out = new int[count];
        for (int i = 0; i < count; i++) out[i] = b[index + i];
        return out;
    }

    public boolean blobLoaded(int sec) { return blobCache[sec] != null; }

    public void close() {
        try { raf.close(); } catch (Throwable t) { }
    }
}
