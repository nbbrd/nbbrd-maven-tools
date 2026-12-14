package example;

import java.util.ServiceLoader;

public class Main {
    public static void main(String[] args) {
        int count = 0;
        for (Runnable plugin : ServiceLoader.load(Runnable.class)) {
            plugin.run();
            count++;
        }
        if (count != 1) {
            throw new IllegalStateException("Expected one plugin, found " + count);
        }
    }
}
