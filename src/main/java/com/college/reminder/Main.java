package com.college.reminder;

import com.college.reminder.controller.AppController;
import com.formdev.flatlaf.FlatLightLaf;

import javax.swing.UIManager;

/**
 * Application entry point for the Smart College Reminder System.
 */
public class Main {

    public static void main(String[] args) {
        try {
            UIManager.setLookAndFeel(new FlatLightLaf());
        } catch (Exception ignored) {
            // Fall back to default Swing Look & Feel if FlatLaf fails
        }

        AppController controller = new AppController();
        controller.start();
    }
}
