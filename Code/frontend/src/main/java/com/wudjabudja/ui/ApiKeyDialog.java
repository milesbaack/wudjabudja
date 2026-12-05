package com.wudjabudja.ui;

import com.wudjabudja.storage.LocalAppSettings;
import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.scene.Scene;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.control.PasswordField;
import javafx.scene.control.TextField;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.Region;
import javafx.scene.layout.StackPane;
import javafx.scene.layout.VBox;
import javafx.stage.Modality;
import javafx.stage.Stage;
import javafx.stage.Window;

/**
 * Clean Compass-themed modal dialog for entering, updating, or clearing the user's
 * personal Gemini API key stored locally in ~/.wudjabudja/settings.properties.
 */
public final class ApiKeyDialog {

    private ApiKeyDialog() {}

    /**
     * Opens the Gemini API Key dialog modally over the given owner window.
     *
     * @return true if the saved API key was changed (saved or cleared), false if cancelled.
     */
    public static boolean show(Window owner) {
        Stage dialog = new Stage();
        dialog.initModality(Modality.APPLICATION_MODAL);
        if (owner != null) {
            dialog.initOwner(owner);
        }
        dialog.setTitle("Gemini API Key — WudjaBudja");
        dialog.setResizable(false);

        final boolean[] changed = {false};
        String existingKey = LocalAppSettings.getGeminiApiKey();

        // Header
        Label badge = new Label("AI CONFIGURATION");
        badge.getStyleClass().addAll("badge", "badge-teal");

        Label title = new Label("Gemini API Key");
        title.getStyleClass().add("page-title");

        Label subtitle = new Label(
                "Enter your personal Google Gemini API key to generate AI itineraries and trip briefings. "
                        + "Stored locally on this device (~/.wudjabudja/settings.properties).");
        subtitle.getStyleClass().add("body-text");
        subtitle.setWrapText(true);

        VBox headerBox = new VBox(6.0, badge, title, subtitle);

        // Masked / Plain input field with Show/Hide toggle
        Label fieldLabel = new Label("API Key");
        fieldLabel.getStyleClass().add("field-label");

        PasswordField maskedField = new PasswordField();
        maskedField.setPromptText("AIza...");
        maskedField.setMaxWidth(Double.MAX_VALUE);

        TextField visibleField = new TextField();
        visibleField.setPromptText("AIza...");
        visibleField.setMaxWidth(Double.MAX_VALUE);
        visibleField.setVisible(false);
        visibleField.setManaged(false);

        if (existingKey != null) {
            maskedField.setText(existingKey);
            visibleField.setText(existingKey);
        }

        // Keep masked and visible text fields synchronized
        maskedField.textProperty().addListener((obs, oldVal, newVal) -> {
            if (!newVal.equals(visibleField.getText())) {
                visibleField.setText(newVal);
            }
        });
        visibleField.textProperty().addListener((obs, oldVal, newVal) -> {
            if (!newVal.equals(maskedField.getText())) {
                maskedField.setText(newVal);
            }
        });

        StackPane inputStack = new StackPane(maskedField, visibleField);
        HBox.setHgrow(inputStack, Priority.ALWAYS);

        Button toggleVisibilityBtn = new Button("Show");
        toggleVisibilityBtn.getStyleClass().add("btn-secondary");
        toggleVisibilityBtn.setMinWidth(68.0);
        toggleVisibilityBtn.setOnAction(e -> {
            boolean showPlain = !visibleField.isVisible();
            visibleField.setVisible(showPlain);
            visibleField.setManaged(showPlain);
            maskedField.setVisible(!showPlain);
            maskedField.setManaged(!showPlain);
            toggleVisibilityBtn.setText(showPlain ? "Hide" : "Show");
            if (showPlain) {
                visibleField.requestFocus();
                visibleField.positionCaret(visibleField.getText().length());
            } else {
                maskedField.requestFocus();
                maskedField.positionCaret(maskedField.getText().length());
            }
        });

        HBox inputRow = new HBox(8.0, inputStack, toggleVisibilityBtn);
        inputRow.setAlignment(Pos.CENTER_LEFT);

        VBox fieldBox = new VBox(6.0, fieldLabel, inputRow);

        // Status banner
        Label statusLabel = new Label();
        statusLabel.setWrapText(true);
        statusLabel.setMaxWidth(Double.MAX_VALUE);
        if (existingKey != null) {
            UiTheme.showStatus(statusLabel,
                    "A personal Gemini API key is saved locally (" + LocalAppSettings.maskApiKey(existingKey) + ").",
                    false);
        } else {
            statusLabel.setText("No local key saved — requests fall back to the backend's GEMINI_API_KEY env var if set.");
            statusLabel.getStyleClass().add("meta-text");
        }

        // Action buttons
        Button clearBtn = new Button("Clear Key");
        clearBtn.getStyleClass().add("btn-secondary");
        clearBtn.setVisible(existingKey != null);
        clearBtn.setManaged(existingKey != null);
        clearBtn.setOnAction(e -> {
            LocalAppSettings.setGeminiApiKey(null);
            changed[0] = true;
            dialog.close();
        });

        Region spacer = new Region();
        HBox.setHgrow(spacer, Priority.ALWAYS);

        Button cancelBtn = new Button("Cancel");
        cancelBtn.getStyleClass().add("btn-secondary");
        cancelBtn.setCancelButton(true);
        cancelBtn.setOnAction(e -> dialog.close());

        Button saveBtn = new Button("Save Key");
        saveBtn.getStyleClass().add("btn-primary");
        saveBtn.setDefaultButton(true);

        Runnable handleSave = () -> {
            String value = maskedField.getText() == null ? "" : maskedField.getText().trim();
            if (value.isEmpty()) {
                UiTheme.showStatus(statusLabel, "Please enter a Gemini API key, or click Clear Key to remove it.", true);
                return;
            }
            LocalAppSettings.setGeminiApiKey(value);
            changed[0] = true;
            dialog.close();
        };

        saveBtn.setOnAction(e -> handleSave.run());
        maskedField.setOnAction(e -> handleSave.run());
        visibleField.setOnAction(e -> handleSave.run());

        HBox buttonRow = new HBox(10.0, clearBtn, spacer, cancelBtn, saveBtn);
        buttonRow.setAlignment(Pos.CENTER_LEFT);

        Region divider = new Region();
        divider.getStyleClass().add("divider");

        VBox card = new VBox(18.0, headerBox, fieldBox, statusLabel, divider, buttonRow);
        card.getStyleClass().add("card");
        card.setPadding(new Insets(26.0, 28.0, 24.0, 28.0));

        StackPane root = new StackPane(card);
        root.getStyleClass().add("app-canvas");
        root.setPadding(new Insets(18.0));

        Scene scene = new Scene(root, 520.0, 340.0);
        UiTheme.apply(scene);
        dialog.setScene(scene);
        dialog.sizeToScene();
        dialog.centerOnScreen();
        dialog.showAndWait();

        return changed[0];
    }
}
