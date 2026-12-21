package com.example.assia;
public final class KeywordEngine {
    static { System.loadLibrary("assia"); }
    private KeywordEngine() {}
    public static native boolean matches(String heard, String keyword);
}
