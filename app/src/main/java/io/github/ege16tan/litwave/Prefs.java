package io.github.ege16tan.litwave;

import android.content.Context;
import android.content.SharedPreferences;

final class Prefs {

    static final String NAME = "litwave_prefs";
    static final String KEY_FAVORITES = "favorites";
    static final String KEY_SORT = "sort_mode";
    static final String KEY_SHUFFLE = "shuffle";
    static final String KEY_REPEAT = "repeat_mode";
    static final String KEY_NOTIFICATION_ASKED = "notification_asked";

    private Prefs() {
    }

    static SharedPreferences get(Context context) {
        return context.getApplicationContext().getSharedPreferences(NAME, Context.MODE_PRIVATE);
    }
}
