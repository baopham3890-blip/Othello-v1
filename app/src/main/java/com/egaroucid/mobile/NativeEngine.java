package com.egaroucid.mobile;

public final class NativeEngine {
    static {
        System.loadLibrary("egaroucid_jni");
    }

    public static native String nativeInit(String resourceDir);
    public static native String nativeSearch(
        int[] board64,
        int turn,
        int level,
        int useBook,
        int bookAcc,
        int useMultiThread
    );
    public static native String nativeAnalyzeAll(
        int[] board64,
        int turn,
        int level,
        int useBook,
        int bookAcc,
        int useMultiThread
    );
}
