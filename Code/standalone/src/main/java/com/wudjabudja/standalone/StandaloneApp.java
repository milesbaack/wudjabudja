package com.wudjabudja.standalone;

import com.wudjabudja.App;
import com.wudjabudja.services.BackendClient;
import com.wudjabudja.ui.Icons;
import com.wudjabudja.ui.UiTheme;
import com.wudjabudja.wudjabudja_backend.WudjabudjaBackendApplication;
import javafx.application.Application;
import javafx.application.Platform;
import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.scene.Scene;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.control.ProgressIndicator;
import javafx.scene.layout.HBox;
import javafx.scene.layout.StackPane;
import javafx.scene.layout.VBox;
import javafx.stage.Stage;
import org.springframework.boot.Banner;
import org.springframework.boot.builder.SpringApplicationBuilder;
import org.springframework.boot.web.server.context.WebServerApplicationContext;
import org.springframework.context.ConfigurableApplicationContext;

import java.io.PrintWriter;
import java.io.StringWriter;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.OffsetDateTime;
import java.util.concurrent.atomic.AtomicBoolean;

/**
 * All-in-one JavaFX application that displays an instant startup splash window,
 * boots the embedded Spring Boot backend + file-backed H2 database on a background thread,
 * wires the frontend HTTP clients to the local embedded port, and guarantees clean
 * shutdown (closing H2 and terminating the JVM) when the window is closed.
 */
public class StandaloneApp extends Application {

    private volatile ConfigurableApplicationContext springContext;
    private final AtomicBoolean shuttingDown = new AtomicBoolean(false);

    @Override
    public void start(Stage primaryStage) {
        Platform.setImplicitExit(true);
        primaryStage.setOnCloseRequest(e -> Platform.exit());

        // Show an immediate splash window so double-clicking WudjaBudja.jar gives instant feedback
        Label statusLabel = new Label("Starting local server & database...");
        statusLabel.getStyleClass().add("welcome-subtitle");
        statusLabel.setWrapText(true);

        ProgressIndicator spinner = new ProgressIndicator();
        spinner.setPrefSize(32.0, 32.0);
        spinner.setMaxSize(32.0, 32.0);

        StackPane badge = new StackPane(Icons.create(Icons.COMPASS, 24, "#FFFFFF"));
        badge.getStyleClass().add("welcome-brand-badge");

        Label brand = new Label("WudjaBudja");
        brand.getStyleClass().add("welcome-brand-title");

        HBox brandRow = new HBox(12.0, badge, brand);
        brandRow.setAlignment(Pos.CENTER);

        VBox splashBox = new VBox(18.0, brandRow, spinner, statusLabel);
        splashBox.setAlignment(Pos.CENTER);
        splashBox.setPadding(new Insets(36.0, 40.0, 36.0, 40.0));

        StackPane splashRoot = new StackPane(splashBox);
        splashRoot.getStyleClass().add("welcome-canvas");

        Scene splashScene = new Scene(splashRoot, 480.0, 280.0);
        UiTheme.apply(splashScene);

        primaryStage.setTitle("WudjaBudja — Starting...");
        primaryStage.setScene(splashScene);
        primaryStage.centerOnScreen();
        primaryStage.show();

        Thread bootThread = new Thread(() -> bootBackendAndLaunchUi(primaryStage, splashBox, spinner, statusLabel),
                "wudjabudja-backend-boot");
        bootThread.setDaemon(true);
        bootThread.start();
    }

    private void bootBackendAndLaunchUi(Stage primaryStage, VBox splashBox,
                                        ProgressIndicator spinner, Label statusLabel) {
        try {
            Path dataDir = Path.of(System.getProperty("user.home"), ".wudjabudja", "data");
            Files.createDirectories(dataDir);
            String dbPath = dataDir.resolve("wudjabudja").toAbsolutePath().toString().replace("\\", "/");

            String jdbcUrl = "jdbc:h2:file:" + dbPath
                    + ";MODE=PostgreSQL;DATABASE_TO_LOWER=TRUE;DEFAULT_NULL_ORDERING=HIGH";

            // Pass as command-line args (highest Spring Boot precedence) so embedded H2
            // always overrides any developer application-local.properties bundled from backend.
            String[] bootArgs = new String[]{
                    "--server.address=127.0.0.1",
                    "--server.port=0",
                    "--spring.datasource.url=" + jdbcUrl,
                    "--spring.datasource.driver-class-name=org.h2.Driver",
                    "--spring.datasource.username=sa",
                    "--spring.datasource.password=",
                    "--spring.jpa.hibernate.ddl-auto=none",
                    "--spring.sql.init.mode=always",
                    "--spring.sql.init.schema-locations=classpath:standalone-schema.sql"
            };

            ConfigurableApplicationContext ctx = new SpringApplicationBuilder(
                    WudjabudjaBackendApplication.class,
                    StandaloneDataInitializer.class
            )
                    .profiles("standalone")
                    .bannerMode(Banner.Mode.OFF)
                    .headless(false)
                    .run(bootArgs);

            if (shuttingDown.get()) {
                closeQuietly(ctx);
                return;
            }

            springContext = ctx;
            int port = ((WebServerApplicationContext) ctx).getWebServer().getPort();
            String baseUrl = "http://127.0.0.1:" + port;
            BackendClient.setBaseUrl(baseUrl);
            System.out.println("WudjaBudja embedded backend listening on " + baseUrl);

            Platform.runLater(() -> {
                if (shuttingDown.get()) return;
                try {
                    new App().start(primaryStage);
                    primaryStage.sizeToScene();
                    primaryStage.centerOnScreen();
                } catch (Throwable uiError) {
                    showStartupFailure(splashBox, spinner, statusLabel, uiError);
                }
            });
        } catch (Throwable bootError) {
            Platform.runLater(() -> showStartupFailure(splashBox, spinner, statusLabel, bootError));
        }
    }

    private void showStartupFailure(VBox splashBox, ProgressIndicator spinner,
                                    Label statusLabel, Throwable error) {
        error.printStackTrace();
        Path logPath = writeStartupLog(error);

        spinner.setVisible(false);
        spinner.setManaged(false);

        Throwable root = rootCause(error);
        String rawDetail = root.getMessage() != null && !root.getMessage().isBlank()
                ? root.getMessage()
                : root.getClass().getSimpleName();

        String detail = rawDetail.contains("Database may be already in use")
                ? "Another copy of WudjaBudja is already running. Close the other window first, then try again."
                : rawDetail;

        statusLabel.setText("Could not start WudjaBudja:\n" + detail
                + (logPath != null ? "\n\nDetails saved to: " + logPath : ""));
        statusLabel.getStyleClass().setAll("welcome-status-error");

        Button closeBtn = new Button("Close");
        closeBtn.getStyleClass().add("welcome-cta-btn");
        closeBtn.setOnAction(e -> Platform.exit());
        splashBox.getChildren().add(closeBtn);
    }

    @Override
    public void stop() {
        shuttingDown.set(true);
        ConfigurableApplicationContext ctx = springContext;
        springContext = null;
        closeQuietly(ctx);
        // Ensure no background HttpClient / Hikari / Tomcat thread keeps a zombie JVM
        // or macOS JavaLauncher process alive after the user closes the window.
        System.exit(0);
    }

    private static void closeQuietly(ConfigurableApplicationContext ctx) {
        if (ctx == null) return;
        try {
            ctx.close();
        } catch (Exception e) {
            System.err.println("WudjaBudja: Error closing embedded backend: " + e.getMessage());
        }
    }

    private static Throwable rootCause(Throwable t) {
        Throwable cur = t;
        while (cur.getCause() != null && cur.getCause() != cur) {
            cur = cur.getCause();
        }
        return cur;
    }

    private static Path writeStartupLog(Throwable error) {
        try {
            Path dir = Path.of(System.getProperty("user.home"), ".wudjabudja");
            Files.createDirectories(dir);
            Path logFile = dir.resolve("startup.log");
            StringWriter sw = new StringWriter();
            sw.append("=== WudjaBudja startup error at ").append(OffsetDateTime.now().toString()).append(" ===\n");
            error.printStackTrace(new PrintWriter(sw));
            Files.writeString(logFile, sw.toString(), StandardCharsets.UTF_8);
            return logFile;
        } catch (Exception ignored) {
            return null;
        }
    }
}
