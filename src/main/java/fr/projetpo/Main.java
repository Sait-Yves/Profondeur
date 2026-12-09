package fr.projetpo;

import java.io.IOException;

public class Main {
    public static void main(String[] args) {
        try {
            int port = resolvePort(args);
            String host = resolveHost();
            WebServer server = new WebServer(host, port);
            Runtime.getRuntime().addShutdownHook(new Thread(server::stop));
            server.start();
            System.out.println("Interface disponible sur http://" + host + ":" + port);
        } catch (IOException | IllegalArgumentException exception) {
            System.err.println("Impossible de démarrer le serveur : " + exception.getMessage());
            System.exit(1);
        }
    }

    private static int resolvePort(String[] args) {
        String rawPort = args.length > 0 ? args[0] : System.getenv("PORT");
        if (rawPort == null || rawPort.trim().isEmpty()) {
            return 8080;
        }
        int port = Integer.parseInt(rawPort.trim());
        if (port < 1 || port > 65535) {
            throw new IllegalArgumentException("Le port doit être compris entre 1 et 65535.");
        }
        return port;
    }

    private static String resolveHost() {
        String host = System.getenv("HOST");
        return host == null || host.trim().isEmpty() ? "0.0.0.0" : host.trim();
    }
}
