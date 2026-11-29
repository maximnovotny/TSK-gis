package cz.tskgis.rtkfoto.data;

import java.io.File;

public class Project {
    public final String name;
    public final File dir;
    public int pointCount;

    public Project(String name, File dir) {
        this.name = name;
        this.dir = dir;
    }
}
