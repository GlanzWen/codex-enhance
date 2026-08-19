package com.cx.core.context;

import java.util.Locale;

public enum ContextType {
    CONSTRAINT,
    ARCHITECTURE,
    CODE,
    ERROR,
    TEST,
    HISTORY;

    public static ContextType parse(String value) {
        if (value == null || value.trim().length() == 0) {
            throw new IllegalArgumentException("上下文类型不能为空");
        }
        try {
            return ContextType.valueOf(value.trim().toUpperCase(Locale.ROOT));
        } catch (IllegalArgumentException e) {
            throw new IllegalArgumentException("上下文类型无效: " + value);
        }
    }
}
