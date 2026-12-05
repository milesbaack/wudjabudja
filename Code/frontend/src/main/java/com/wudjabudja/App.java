package com.wudjabudja;

import com.wudjabudja.navigation.NavigationManager;
import com.wudjabudja.storage.LocalAppSettings;
import com.wudjabudja.ui.UiTheme;
import javafx.application.Application;
import javafx.fxml.FXMLLoader;
import javafx.scene.Parent;
import javafx.stage.Stage;

public class App extends Application {

    @Override
    public void start(Stage primaryStage) throws Exception {
        if (LocalAppSettings.isFirstLaunch()) {
            Parent root = FXMLLoader.load(getClass().getResource("/com/wudjabudja/views/WelcomeView.fxml"));
            UiTheme.showWelcomeScene(primaryStage, root, "WudjaBudja — Welcome");
        } else {
            NavigationManager.getInstance().setInitialViewPath("/com/wudjabudja/views/DashboardView.fxml");
            Parent root = FXMLLoader.load(getClass().getResource("/com/wudjabudja/views/MainView.fxml"));
            UiTheme.showMainScene(primaryStage, root, "WudjaBudja — Group Travel Planner");
        }
    }

    public static void main(String[] args) {
        launch(args);
    }
}
