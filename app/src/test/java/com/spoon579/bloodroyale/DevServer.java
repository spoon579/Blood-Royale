package com.spoon579.bloodroyale;

import java.io.File;
import java.io.FileInputStream;

/** Runs the game on a computer instead of a tablet. See the README. */
public final class DevServer {

    public static void main(String[] args) throws Exception {
        int port = args.length > 0 ? Integer.parseInt(args[0]) : 8110;
        String host = args.length > 1 ? args[1] : "localhost";
        Server server = new Server(new File("game.json"), name -> new FileInputStream(new File("app/src/main/assets", name)));
        server.start(port);
        server.setUrl("http://" + host + ":" + port);
        System.out.println("Table: http://localhost:" + port + "/table   Phones: http://" + host + ":" + port);
        Thread.currentThread().join();
    }
}
