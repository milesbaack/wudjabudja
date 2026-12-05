package com.wudjabudja.controllers;

import com.wudjabudja.navigation.NavigationManager;
import com.wudjabudja.session.AppSession;
import com.wudjabudja.storage.LocalAppSettings;
import com.wudjabudja.ui.Icons;
import com.wudjabudja.ui.UiTheme;
import javafx.application.Platform;
import javafx.event.ActionEvent;
import javafx.fxml.FXML;
import javafx.fxml.Initializable;
import javafx.scene.Node;
import javafx.scene.control.Button;
import javafx.scene.control.ContentDisplay;
import javafx.scene.control.Label;
import javafx.scene.control.PasswordField;
import javafx.scene.control.TextField;
import javafx.scene.layout.StackPane;
import javafx.scene.layout.VBox;
import javafx.stage.Stage;

import java.net.URL;
import java.util.List;
import java.util.ResourceBundle;

/**
 * Controller for the multi-page first-time onboarding tutorial and Gemini API key setup screen.
 * Walks new users through how WudjaBudja works (3 tutorial pages) and ends with prompting them
 * to enter their personal Google Gemini API key.
 */
public class WelcomeController implements Initializable {

    private static final int TOTAL_PAGES = 4;
    private static final int API_KEY_PAGE_INDEX = TOTAL_PAGES - 1;

    @FXML private StackPane brandLogoBadge;

    // Top step pills
    @FXML private Button stepPill0;
    @FXML private Button stepPill1;
    @FXML private Button stepPill2;
    @FXML private Button stepPill3;

    // Pages
    @FXML private VBox page0;
    @FXML private VBox page1;
    @FXML private VBox page2;
    @FXML private VBox page3;

    // Page icons
    @FXML private StackPane p0Icon1;
    @FXML private StackPane p0Icon2;
    @FXML private StackPane p0Icon3;
    @FXML private StackPane p0Icon4;

    @FXML private StackPane p1Icon1;
    @FXML private StackPane p1Icon2;
    @FXML private StackPane p1Icon3;
    @FXML private StackPane p1TipIcon;

    @FXML private StackPane p2Icon1;
    @FXML private StackPane p2Icon2;
    @FXML private StackPane p2Icon3;
    @FXML private StackPane p2TipIcon;

    @FXML private StackPane p3KeyIcon;

    // API key controls (Page 4)
    @FXML private PasswordField apiKeyMaskedField;
    @FXML private TextField apiKeyVisibleField;
    @FXML private Button toggleKeyVisibilityBtn;
    @FXML private Label apiKeyStatusLabel;

    // Bottom navigation controls
    @FXML private Button backBtn;
    @FXML private Button dot0;
    @FXML private Button dot1;
    @FXML private Button dot2;
    @FXML private Button dot3;
    @FXML private Button secondaryActionBtn;
    @FXML private Button primaryActionBtn;

    private List<VBox> pages;
    private List<Button> stepPills;
    private List<Button> dots;

    private int currentPage = 0;
    private boolean returningUser;
    private String initialSavedKey;

    @Override
    public void initialize(URL location, ResourceBundle resources) {
        pages = List.of(page0, page1, page2, page3);
        stepPills = List.of(stepPill0, stepPill1, stepPill2, stepPill3);
        dots = List.of(dot0, dot1, dot2, dot3);

        returningUser = LocalAppSettings.hasCompletedOnboarding();
        initialSavedKey = LocalAppSettings.getGeminiApiKey();

        initIcons();
        initApiKeyFields();
        showPage(0, false);
    }

    private void initIcons() {
        setIcon(brandLogoBadge, Icons.COMPASS, 22, "#FFFFFF");

        setIcon(p0Icon1, Icons.COMPASS, 19, "#2DD4BF");
        setIcon(p0Icon2, Icons.SLIDERS, 19, "#2DD4BF");
        setIcon(p0Icon3, Icons.SPARKLES, 19, "#2DD4BF");
        setIcon(p0Icon4, Icons.BOOK, 19, "#2DD4BF");

        setIcon(p1Icon1, Icons.COMPASS, 20, "#2DD4BF");
        setIcon(p1Icon2, Icons.USERS, 20, "#2DD4BF");
        setIcon(p1Icon3, Icons.SLIDERS, 20, "#2DD4BF");
        setIcon(p1TipIcon, Icons.CHECK, 16, "#2DD4BF");

        setIcon(p2Icon1, Icons.SPARKLES, 20, "#2DD4BF");
        setIcon(p2Icon2, Icons.AWARD, 20, "#2DD4BF");
        setIcon(p2Icon3, Icons.BOOK, 20, "#2DD4BF");
        setIcon(p2TipIcon, Icons.SPARKLES, 16, "#2DD4BF");

        setIcon(p3KeyIcon, Icons.KEY, 20, "#2DD4BF");

        if (backBtn != null) {
            backBtn.setGraphic(Icons.create(Icons.ARROW_LEFT, 15, "#FFFFFF"));
        }
        if (primaryActionBtn != null) {
            primaryActionBtn.setGraphic(Icons.create(Icons.ARROW_RIGHT, 16, "#FFFFFF"));
            primaryActionBtn.setContentDisplay(ContentDisplay.RIGHT);
        }
    }

    private void initApiKeyFields() {
        if (apiKeyMaskedField == null || apiKeyVisibleField == null) {
            return;
        }

        if (initialSavedKey != null) {
            apiKeyMaskedField.setText(initialSavedKey);
            apiKeyVisibleField.setText(initialSavedKey);
            setApiKeyStatus(
                    "A Gemini API key is already saved on this device (" + LocalAppSettings.maskApiKey(initialSavedKey) + "). You can keep or update it below.",
                    "welcome-status-success"
            );
        } else {
            setApiKeyStatus(
                    "No local key saved yet. Paste your Gemini API key above to enable AI itineraries and trip briefings.",
                    "welcome-status-info"
            );
        }

        // Keep masked and visible inputs synchronized
        apiKeyMaskedField.textProperty().addListener((obs, oldVal, newVal) -> {
            if (!newVal.equals(apiKeyVisibleField.getText())) {
                apiKeyVisibleField.setText(newVal);
            }
            refreshPrimaryCtaForCurrentPage();
        });
        apiKeyVisibleField.textProperty().addListener((obs, oldVal, newVal) -> {
            if (!newVal.equals(apiKeyMaskedField.getText())) {
                apiKeyMaskedField.setText(newVal);
            }
            refreshPrimaryCtaForCurrentPage();
        });
    }

    // ---------- Step navigation handlers ----------

    @FXML
    public void handleStepPill0(ActionEvent event) {
        showPage(0, true);
    }

    @FXML
    public void handleStepPill1(ActionEvent event) {
        showPage(1, true);
    }

    @FXML
    public void handleStepPill2(ActionEvent event) {
        showPage(2, true);
    }

    @FXML
    public void handleStepPill3(ActionEvent event) {
        showPage(3, true);
    }

    @FXML
    public void handleBack(ActionEvent event) {
        if (currentPage > 0) {
            showPage(currentPage - 1, true);
        }
    }

    @FXML
    public void handleSecondaryAction(ActionEvent event) {
        if (currentPage < API_KEY_PAGE_INDEX) {
            showPage(API_KEY_PAGE_INDEX, true);
        } else {
            // Skip for now without overwriting any existing saved key
            enterApp(event, false);
        }
    }

    @FXML
    public void handlePrimaryAction(ActionEvent event) {
        if (currentPage < API_KEY_PAGE_INDEX) {
            showPage(currentPage + 1, true);
            return;
        }

        String enteredKey = currentEnteredKey();
        if (enteredKey.isEmpty()) {
            setApiKeyStatus(
                    "Please enter your Gemini API key above, or click \"Skip for now\" to add it later from the sidebar.",
                    "welcome-status-error"
            );
            focusActiveKeyField();
            return;
        }

        LocalAppSettings.setGeminiApiKey(enteredKey);
        enterApp(event, true);
    }

    @FXML
    public void handleToggleKeyVisibility(ActionEvent event) {
        if (apiKeyMaskedField == null || apiKeyVisibleField == null || toggleKeyVisibilityBtn == null) {
            return;
        }
        boolean showPlain = !apiKeyVisibleField.isVisible();
        apiKeyVisibleField.setVisible(showPlain);
        apiKeyVisibleField.setManaged(showPlain);
        apiKeyMaskedField.setVisible(!showPlain);
        apiKeyMaskedField.setManaged(!showPlain);
        toggleKeyVisibilityBtn.setText(showPlain ? "Hide" : "Show");
        focusActiveKeyField();
    }

    // ---------- Internal view-state helpers ----------

    private void showPage(int index, boolean animate) {
        int clamped = Math.max(0, Math.min(TOTAL_PAGES - 1, index));
        boolean changed = clamped != currentPage || !animate;
        currentPage = clamped;

        for (int i = 0; i < pages.size(); i++) {
            VBox page = pages.get(i);
            if (page == null) continue;
            boolean active = (i == currentPage);
            page.setVisible(active);
            page.setManaged(active);
            if (active && animate && changed) {
                UiTheme.fadeIn(page);
            }
        }

        for (int i = 0; i < stepPills.size(); i++) {
            Button pill = stepPills.get(i);
            if (pill == null) continue;
            pill.getStyleClass().removeAll("welcome-step-pill", "welcome-step-pill-active", "welcome-step-pill-done");
            if (i == currentPage) {
                pill.getStyleClass().add("welcome-step-pill-active");
            } else if (i < currentPage) {
                pill.getStyleClass().add("welcome-step-pill-done");
            } else {
                pill.getStyleClass().add("welcome-step-pill");
            }
        }

        for (int i = 0; i < dots.size(); i++) {
            Button dot = dots.get(i);
            if (dot == null) continue;
            dot.getStyleClass().removeAll("welcome-dot", "welcome-dot-active");
            dot.getStyleClass().add(i == currentPage ? "welcome-dot-active" : "welcome-dot");
        }

        if (backBtn != null) {
            backBtn.setVisible(currentPage > 0);
            backBtn.setDisable(currentPage == 0);
        }

        if (secondaryActionBtn != null) {
            if (currentPage < API_KEY_PAGE_INDEX) {
                secondaryActionBtn.setText("Skip to API Key");
            } else {
                secondaryActionBtn.setText(returningUser ? "Back to App" : "Skip for now");
            }
        }

        refreshPrimaryCtaForCurrentPage();

        if (currentPage == API_KEY_PAGE_INDEX) {
            Platform.runLater(this::focusActiveKeyField);
        }
    }

    private void refreshPrimaryCtaForCurrentPage() {
        if (primaryActionBtn == null) return;
        if (currentPage < API_KEY_PAGE_INDEX) {
            primaryActionBtn.setText(currentPage == API_KEY_PAGE_INDEX - 1 ? "Set Up API Key" : "Next");
            return;
        }
        String entered = currentEnteredKey();
        if (returningUser) {
            boolean unchanged = initialSavedKey != null && initialSavedKey.equals(entered);
            primaryActionBtn.setText(unchanged ? "Continue to App" : "Save Key & Continue");
        } else {
            primaryActionBtn.setText("Save Key & Get Started");
        }
    }

    private void enterApp(ActionEvent event, boolean savedKey) {
        boolean firstTime = !returningUser;
        LocalAppSettings.markOnboardingCompleted();

        if (firstTime && savedKey) {
            AppSession.setFlashMessage("Gemini API key saved! Create your first trip below to get started.", false);
        }

        NavigationManager.getInstance().setInitialViewPath(
                firstTime
                        ? "/com/wudjabudja/views/TripSetupView.fxml"
                        : "/com/wudjabudja/views/DashboardView.fxml"
        );

        Stage stage = (Stage) ((Node) event.getSource()).getScene().getWindow();
        NavigationManager.getInstance().switchScene(stage, "/com/wudjabudja/views/MainView.fxml");
    }

    private String currentEnteredKey() {
        if (apiKeyMaskedField == null || apiKeyMaskedField.getText() == null) {
            return "";
        }
        return apiKeyMaskedField.getText().trim();
    }

    private void focusActiveKeyField() {
        if (apiKeyVisibleField != null && apiKeyVisibleField.isVisible()) {
            apiKeyVisibleField.requestFocus();
            apiKeyVisibleField.positionCaret(apiKeyVisibleField.getText().length());
        } else if (apiKeyMaskedField != null) {
            apiKeyMaskedField.requestFocus();
            apiKeyMaskedField.positionCaret(apiKeyMaskedField.getText().length());
        }
    }

    private void setApiKeyStatus(String message, String styleClass) {
        if (apiKeyStatusLabel == null) return;
        apiKeyStatusLabel.setText(message);
        apiKeyStatusLabel.getStyleClass().removeAll(
                "welcome-status-success", "welcome-status-error", "welcome-status-info"
        );
        apiKeyStatusLabel.getStyleClass().add(styleClass);
    }

    private static void setIcon(StackPane container, String svgPath, double size, String color) {
        if (container != null) {
            container.getChildren().setAll(Icons.create(svgPath, size, color));
        }
    }
}
