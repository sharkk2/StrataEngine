package org.sharkk2.sengine.core.classes;

import org.lwjgl.opengl.EXTTextureFilterAnisotropic;

import static org.lwjgl.opengl.GL43.*;

public class Texture {
    private final int id;
    private final int width;
    private final int height;
    private final int target;  // GL_TEXTURE_2D, GL_TEXTURE_3D, GL_TEXTURE_CUBE_MAP
    private final int flags;
    private final String path;
    private final long bytes;
    private boolean deleted;
    private static long totalBytes;

    public Texture(int id, int width, int height, int target, int flags, String path, long bytes) {
        this.id = id;
        this.width = width;
        this.height = height;
        this.target = target;
        this.flags = flags;
        this.bytes = bytes;
        if (id != -1) totalBytes += bytes;
        this.path = path;
    }

    public int getID() {return id;}
    public int getWidth() {return width;}
    public int getHeight() {return height;}
    public int getTarget() {return target;}
    public int getFlags() {return flags;}
    public String getPath() {return path;}

    public boolean hasFlag(int flag) {return (flags & flag) != 0;}

    public void setAnisotropy(float level) {
        if (id==-1) return;
        float maxAniso = glGetFloat(EXTTextureFilterAnisotropic.GL_MAX_TEXTURE_MAX_ANISOTROPY_EXT);
        float aniso = Math.clamp(level, 1.0f, maxAniso);
        glBindTexture(target, id);
        glTexParameterf(target, EXTTextureFilterAnisotropic.GL_TEXTURE_MAX_ANISOTROPY_EXT, aniso);
        glBindTexture(target, 0);
    }

    public void bind(int unit) {
        if (id==-1) return;
        glActiveTexture(GL_TEXTURE0 + unit);
        glBindTexture(target, id);
    }

    public void unbind() {
        if (id == -1 || deleted) return;
        deleted = true;
        totalBytes -= bytes;
        glBindTexture(target, 0);
    }

    public void delete() {
        glDeleteTextures(id);
    }

    public long getBytes() {return bytes;}
    public static long getTotalBytes() {return totalBytes;}

    public static Texture emptyTexture() {
        return new Texture(-1, 0, 0, 0, 0, "", 0);
    }
}