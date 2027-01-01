/*
 * Copyright (c) 2026 OpenManager
 * All Rights Reserved.
 */

package me.zhanghai.android.files.extensions;

import android.content.Context;

/**
 * What a plugin with code (see {@link OmPluginCode}) does without a screen, until the person stops
 * it: {@link OmPluginService} keeps it going. Built apart against this file, like
 * {@link PluginScreen}.
 */
public interface PluginService {
    int NO = 0;
    int YES = 1;
    int MORE = 2;

    /** Off the main thread. What it throws is told to the person. */
    void start(Host host) throws Exception;

    /** Off the main thread, also after a start that failed. */
    void stop();

    /** From any thread. */
    interface Host {
        Context context();

        /**
         * For a service that only waits most of the time (see {@link OmPluginCode#rests}): the phone
         * and its Wi-Fi are kept awake from true to false. The others always have them awake.
         */
        void awake(boolean isAwake);

        /** The text of its notification. */
        void status(String text);

        /**
         * Asks the person, wherever they are in the phone, and waits: {@link #YES}, {@link #MORE}
         * if they chose the button {@code more} (that can be null), or {@link #NO}, also when
         * nobody answers.
         */
        int ask(String title, String text, String more) throws InterruptedException;

        /** The same with its own words for yes and for no; without {@code no}, it is only to be read. */
        int ask(String title, String text, String more, String yes, String no) throws InterruptedException;
    }
}
