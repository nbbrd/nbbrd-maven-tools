package nbbrd.bundle.maven.plugin;

import java.io.File;

/** A local plugin package and, for NetBeans, its target cluster. */
public final class Plugin {

    private File file;
    private String cluster;

    public File getFile() {
        return file;
    }

    public void setFile(File file) {
        this.file = file;
    }

    public String getCluster() {
        return cluster;
    }

    public void setCluster(String cluster) {
        this.cluster = cluster;
    }
}
