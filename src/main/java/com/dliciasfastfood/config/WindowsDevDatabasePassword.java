package com.dliciasfastfood.config;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.util.Base64;
import java.util.Map;
import java.util.concurrent.TimeUnit;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.EnvironmentPostProcessor;
import org.springframework.core.env.ConfigurableEnvironment;
import org.springframework.core.env.MapPropertySource;

public class WindowsDevDatabasePassword implements EnvironmentPostProcessor {

    private static final String READ_PASSWORD = """
            $ErrorActionPreference = 'Stop'
            $ProgressPreference = 'SilentlyContinue'
            Import-Module (Join-Path $PSHOME 'Modules\\Microsoft.PowerShell.Security\\Microsoft.PowerShell.Security.psd1')
            $path = Join-Path $env:LOCALAPPDATA 'DliciasFastFood\\postgres-dev.dpapi'
            $secure = (Get-Content -Raw -LiteralPath $path).Trim() | ConvertTo-SecureString
            try {
                $password = [System.Net.NetworkCredential]::new('', $secure).Password
                [Convert]::ToBase64String([Text.Encoding]::UTF8.GetBytes($password))
            } finally {
                $secure.Dispose()
            }
            """;

    @Override
    public void postProcessEnvironment(ConfigurableEnvironment environment, SpringApplication application) {
        if (!"true".equalsIgnoreCase(System.getenv("DLICIAS_USE_WINDOWS_DB_CREDENTIAL"))
                || !"jdbc:postgresql://127.0.0.1:5432/dlicias_fast_food"
                        .equals(environment.getProperty("spring.datasource.url"))
                || !"postgres".equals(environment.getProperty("spring.datasource.username"))
                || !environment.getProperty("spring.datasource.password", "").isEmpty()) {
            return;
        }

        String password = readPassword();
        environment.getPropertySources().addFirst(new MapPropertySource(
                "dliciasWindowsDevCredential", Map.of("spring.datasource.password", password)));
    }

    private String readPassword() {
        String powerShell = Path.of(System.getenv("SystemRoot"), "System32", "WindowsPowerShell", "v1.0",
                "powershell.exe").toString();
        String command = Base64.getEncoder().encodeToString(READ_PASSWORD.getBytes(StandardCharsets.UTF_16LE));
        String message = "No se pudo leer la credencial local. Ejecuta .vscode/setup-postgres.ps1 "
                + "con tu cuenta de Windows.";

        try {
            ProcessBuilder reader = new ProcessBuilder(powerShell, "-NoProfile", "-NonInteractive", "-EncodedCommand", command)
                    .redirectError(ProcessBuilder.Redirect.DISCARD);
            // Use Windows PowerShell's own modules, even when Java inherited PowerShell 7's module path.
            reader.environment().remove("PSModulePath");
            Process process = reader.start();
            if (!process.waitFor(10, TimeUnit.SECONDS)) {
                process.destroyForcibly();
                throw new IllegalStateException(message);
            }
            if (process.exitValue() != 0) {
                throw new IllegalStateException(message);
            }
            String encoded = new String(process.getInputStream().readAllBytes(), StandardCharsets.US_ASCII).trim();
            if (encoded.isEmpty()) {
                throw new IllegalStateException(message);
            }
            return new String(Base64.getDecoder().decode(encoded), StandardCharsets.UTF_8);
        } catch (InterruptedException error) {
            Thread.currentThread().interrupt();
            throw new IllegalStateException(message, error);
        } catch (IOException | IllegalArgumentException error) {
            throw new IllegalStateException(message, error);
        }
    }
}
