package com.wudjabudja.standalone;

import com.wudjabudja.App;
import com.wudjabudja.services.BackendClient;
import com.wudjabudja.wudjabudja_backend.WudjabudjaBackendApplication;
import javafx.application.Application;
import javafx.scene.control.Alert;
import javafx.stage.Stage;
import org.springframework.boot.Banner;
import org.springframework.boot.builder.SpringApplicationBuilder;
import org.springframework.boot.web.server.context.WebServerApplicationContext;
import org.springframework.context.ConfigurableApplicationContext;

import java.nio.file.Files;
import java.nio.file.Path;

/**
 * All-in-one JavaFX application that boots the embedded Spring Boot backend +
 * file-backed H2 database automatically on launch, points the frontend HTTP clients
 * at the local embedded port, and shuts everything down cleanly on exit.
 */
public class StandaloneApp extends Application {

    private ConfigurableApplicationContext springContext;
    private Throwable startupError;

    @Override
    public void init() {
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

            springContext = new SpringApplicationBuilder(
                    WudjabudjaBackendApplication.class,
                    StandaloneDataInitializer.class
            )
                    .profiles("standalone")
                    .bannerMode(Banner.Mode.OFF)
                    .headless(false)
                    .run(bootArgs);

            int port = ((WebServerApplicationContext) springContext).getWebServer().getPort();
            String baseUrl = "http://127.0.0.1:" + port;
            BackendClient.setBaseUrl(baseUrl);
            System.out.println("WudjaBudja embedded backend listening on " + baseUrl);
        } catch (Throwable t) {
            startupError = t;
            t.printStackTrace();
        }
    }

    @Override
    public void start(Stage primaryStage) throws Exception {
        if (startupError != null) {
            Alert alert = new Alert(Alert.AlertType.ERROR);
            alert.setTitle("WudjaBudja Startup Error");
            alert.setHeaderText("Could not start the embedded WudjaBudja backend.");
            alert.setContentText(startupError.getMessage() != null
                    ? startupError.getMessage()
                    : startupError.getClass().getSimpleName());
            alert.showAndWait();
            return;
        }
        new App().start(primaryStage);
    }

    @Override
    public void stop() {
        if (springContext != null) {
            try {
                springContext.close();
            } catch (Exception e) {
                System.err.println("WudjaBudja: Error closing embedded backend: " + e.getMessage());
            }
        }
    }
}
