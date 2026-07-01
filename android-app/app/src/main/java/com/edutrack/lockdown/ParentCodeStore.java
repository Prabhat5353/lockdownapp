package com.edutrack.lockdown;

import android.content.Context;

final class ParentCodeStore {
    static final String DEFAULT_CODE = "999";

    private ParentCodeStore() {
    }

    static boolean verify(Context context, String code) {
        String clean = code == null ? "" : code.trim();
        return DEFAULT_CODE.equals(clean);
    }

    static String getCode(Context context) {
        return DEFAULT_CODE;
    }

    static void setCode(Context context, String code) {
        // No offline code is saved!
    }
}
