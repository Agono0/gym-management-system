package com.gym.tools;

import javafx.application.Application;

import java.util.Arrays;

public final class AppLauncher {

    private AppLauncher() {}

    @SuppressWarnings("unchecked")
    public static void main(String[] args) throws Exception {
        if (args.length == 0) {
            throw new IllegalArgumentException(
                    "usage: AppLauncher <javafx.application.Application subclass> [args...]");
        }
        Class<?> type = Class.forName(args[0]);
        if (!Application.class.isAssignableFrom(type)) {
            throw new IllegalArgumentException(args[0] + " does not extend javafx.application.Application");
        }
        Application.launch((Class<? extends Application>) type, Arrays.copyOfRange(args, 1, args.length));
    }
}
