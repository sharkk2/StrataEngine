package org.sharkk2.sengine.core.systems.loaders;

import org.lwjgl.BufferUtils;
import org.lwjgl.opengl.EXTTextureCompressionS3TC;
import org.lwjgl.opengl.EXTTextureFilterAnisotropic;
import org.sharkk2.sengine.Engine;
import org.sharkk2.sengine.Logger;
import org.sharkk2.sengine.core.classes.Texture;

import javax.imageio.ImageIO;
import java.awt.image.BufferedImage;
import java.io.IOException;
import java.io.InputStream;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.FloatBuffer;
import java.nio.file.Files;
import java.nio.file.Paths;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import static org.lwjgl.opengl.GL43.*;
import static org.lwjgl.stb.STBImage.*;

public class TextureLoader {
    public static final int TEXTURE_FLIPPED = 1;
    public static final int TEXTURE_BLENDED = 1 << 1;
    public static final int TEXTURE_REPEATED = 1 << 2;
    public static final int TEXTURE_NO_MIPMAP = 1 << 3;
    public static final int TEXTURE_NO_ANISOTROPY = 1 << 4;
    public static final int TEXTURE_RECONSTRUCT_Z = 1 << 5;
    public static final int TEXTURE_INVERT_GREEN = 1 << 6;
    public static final int TEXTURE_FORCE_WHITE_R = 1 << 7;
    public static final int TEXTURE_NONE = 0;
    private final Map<String, Texture> textureCache = new HashMap<>();
    private final Engine engine;

    TextureLoader(Engine engine) {this.engine = engine;}

    public Texture loadCubeMapTexture(String[] faces) {
        if (faces.length != 6) throw new IllegalArgumentException("Cubemap requires exactly 6 textures");
        String key = "cube|" + String.join("|", faces);
        Texture cached = textureCache.get(key);
        if (cached != null) return cached;

        int texID = glGenTextures();
        glBindTexture(GL_TEXTURE_CUBE_MAP, texID);
        int width = 0, height = 0;
        for (int i = 0; i < 6; i++) {
            try (InputStream in = TextureLoader.class.getClassLoader().getResourceAsStream(faces[i])) {
                if (in == null) throw new RuntimeException("Failed to load cubemap face: " + faces[i]);

                BufferedImage image = ImageIO.read(in);
                width = image.getWidth();
                height = image.getHeight();
                int[] pixels = new int[width * height];
                image.getRGB(0, 0, width, height, pixels, 0, width);
                ByteBuffer buffer = BufferUtils.createByteBuffer(width * height * 4);
                for (int y = 0; y < height; y++) {
                    for (int x = 0; x < width; x++) {
                        int pixel = pixels[y * width + x];
                        buffer.put((byte) ((pixel >> 16) & 0xFF)); // R
                        buffer.put((byte) ((pixel >> 8) & 0xFF));  // G
                        buffer.put((byte) (pixel & 0xFF));         // B
                        buffer.put((byte) ((pixel >> 24) & 0xFF)); // A
                    }
                }

                buffer.flip();
                glTexImage2D(GL_TEXTURE_CUBE_MAP_POSITIVE_X + i, 0, GL_RGBA8, width, height, 0, GL_RGBA, GL_UNSIGNED_BYTE, buffer);
            } catch (IOException e) {
                Logger.error("Oops! failed to load cube map texture ):");
                throw new RuntimeException("Failed to load cubemap face: " + faces[i], e);
            }
        }

        glTexParameteri(GL_TEXTURE_CUBE_MAP, GL_TEXTURE_MIN_FILTER, GL_LINEAR);
        glTexParameteri(GL_TEXTURE_CUBE_MAP, GL_TEXTURE_MAG_FILTER, GL_LINEAR);
        glTexParameteri(GL_TEXTURE_CUBE_MAP, GL_TEXTURE_WRAP_S, GL_CLAMP_TO_EDGE);
        glTexParameteri(GL_TEXTURE_CUBE_MAP, GL_TEXTURE_WRAP_T, GL_CLAMP_TO_EDGE);
        glTexParameteri(GL_TEXTURE_CUBE_MAP, GL_TEXTURE_WRAP_R, GL_CLAMP_TO_EDGE);
        glBindTexture(GL_TEXTURE_CUBE_MAP, 0);

        Texture tex = new Texture(texID, width, height, GL_TEXTURE_CUBE_MAP, TEXTURE_NONE, faces[0], (long) width * height * 4 * 6);
        textureCache.put(key, tex);
        return tex;
    }

    public Texture loadLutTexture(String cubeTexPath) {
        String key = "lut|" + cubeTexPath;
        Texture cached = textureCache.get(key);
        if (cached != null) return cached;

        List<Float> values = new ArrayList<>();
        int size = 0;
        try {
            for (String line : Files.readAllLines(Paths.get(cubeTexPath))) {
                line = line.trim();

                if (line.startsWith("LUT_3D_SIZE")) {
                    size = Integer.parseInt(line.split(" ")[1]);
                } else if (!line.isEmpty() && Character.isDigit(line.charAt(0))) {
                    String[] p = line.split("\\s+");
                    values.add(Float.parseFloat(p[0]));
                    values.add(Float.parseFloat(p[1]));
                    values.add(Float.parseFloat(p[2]));
                }
            }
        } catch (IOException e) {
            Logger.error("Oops! failed to load LUT texture '" + cubeTexPath + "': " + e.getMessage());
            return null;
        }

        FloatBuffer buffer = BufferUtils.createFloatBuffer(values.size()); // less headache
        for (float f : values) {buffer.put(f);}
        buffer.flip();

        int texID = glGenTextures();
        glBindTexture(GL_TEXTURE_3D, texID);
        glTexImage3D(GL_TEXTURE_3D, 0, GL_RGB16F, size, size, size, 0, GL_RGB, GL_FLOAT, buffer);
        glTexParameteri(GL_TEXTURE_3D, GL_TEXTURE_MIN_FILTER, GL_LINEAR);
        glTexParameteri(GL_TEXTURE_3D, GL_TEXTURE_MAG_FILTER, GL_LINEAR);
        glTexParameteri(GL_TEXTURE_3D, GL_TEXTURE_WRAP_S, GL_CLAMP_TO_EDGE);
        glTexParameteri(GL_TEXTURE_3D, GL_TEXTURE_WRAP_T, GL_CLAMP_TO_EDGE);
        glTexParameteri(GL_TEXTURE_3D, GL_TEXTURE_WRAP_R, GL_CLAMP_TO_EDGE);
        glBindTexture(GL_TEXTURE_3D, 0);

        Texture tex = new Texture(texID, size, size, GL_TEXTURE_3D, TEXTURE_NONE, cubeTexPath, (long) size * size * size * 6);
        textureCache.put(key, tex);
        return tex;
    }

    void applyFlags(int flags) {
        boolean blended = (flags & TEXTURE_BLENDED) != 0;
        boolean repeated = (flags & TEXTURE_REPEATED) != 0;
        boolean noMipmap = (flags & TEXTURE_NO_MIPMAP) != 0;
        boolean noAniso = (flags & TEXTURE_NO_ANISOTROPY) != 0;
        if (blended) {
            int minFilter = noMipmap ? GL_LINEAR : GL_LINEAR_MIPMAP_LINEAR;
            glTexParameteri(GL_TEXTURE_2D, GL_TEXTURE_MIN_FILTER, minFilter);
            glTexParameteri(GL_TEXTURE_2D, GL_TEXTURE_MAG_FILTER, GL_LINEAR);
        } else {
            int minFilter = noMipmap ? GL_NEAREST : GL_NEAREST_MIPMAP_NEAREST;
            glTexParameteri(GL_TEXTURE_2D, GL_TEXTURE_MIN_FILTER, minFilter);
            glTexParameteri(GL_TEXTURE_2D, GL_TEXTURE_MAG_FILTER, GL_NEAREST);
        }

        int wrap = repeated ? GL_REPEAT : GL_CLAMP_TO_EDGE;
        glTexParameteri(GL_TEXTURE_2D, GL_TEXTURE_WRAP_S, wrap);
        glTexParameteri(GL_TEXTURE_2D, GL_TEXTURE_WRAP_T, wrap);

        if (!noAniso && !noMipmap && blended) {
            float ratio = (int) engine.getValue("anisotropic_filtering");
            float maxAniso = glGetFloat(EXTTextureFilterAnisotropic.GL_MAX_TEXTURE_MAX_ANISOTROPY_EXT);
            float aniso = Math.clamp(ratio, 1.0f, maxAniso);
            glTexParameterf(GL_TEXTURE_2D, EXTTextureFilterAnisotropic.GL_TEXTURE_MAX_ANISOTROPY_EXT, aniso);
        }
    }

    // package level privacy cuz im gonna use this in the AssetLoader
    int uploadPixels(ByteBuffer data, int width, int height, int flags) {
        int id = glGenTextures();
        glBindTexture(GL_TEXTURE_2D, id);
        glTexImage2D(GL_TEXTURE_2D, 0, GL_RGBA, width, height, 0, GL_RGBA, GL_UNSIGNED_BYTE, data);
        glGenerateMipmap(GL_TEXTURE_2D);
        applyFlags(flags);
        glBindTexture(GL_TEXTURE_2D, 0);
        return id;
    }

    private Texture loadDDS(String path, int flags) {
        ByteBuffer buf;
        try {
            byte[] bytes = Files.readAllBytes(Paths.get(path));
            buf = BufferUtils.createByteBuffer(bytes.length).put(bytes).flip();
        } catch (IOException e) {
            Logger.error("Could not load texture '" + path + "': " + e.getMessage());
            return null;
        }

        buf.order(ByteOrder.LITTLE_ENDIAN);
        if (buf.limit() < 128 || buf.getInt(0) != 0x20534444) { // "DDS "
            Logger.error("Not a valid DDS file: '" + path + "'");
            return null;
        }

        int height = buf.getInt(12), width = buf.getInt(16);
        int mips = Math.max(1, buf.getInt(28));
        int fourCC = buf.getInt(84);
        int offset = 128;

        // normalize legacy fourCCs to DXGI codes
        int dxgi = switch (fourCC) {
            case 0x31545844 -> 71; // DXT1
            case 0x33545844 -> 74; // DXT3
            case 0x35545844 -> 77; // DXT5
            case 0x31495441, 0x55344342 -> 80; // ATI1 / BC4U
            case 0x32495441, 0x55354342 -> 83; // ATI2 / BC5U
            case 0x30315844 -> { offset = 148; yield buf.getInt(128); } // DX10
            default -> 0;
        };

        // sRGB variants are loaded as linear, same as the stb path
        int format = switch (dxgi) {
            case 71, 72 -> EXTTextureCompressionS3TC.GL_COMPRESSED_RGBA_S3TC_DXT1_EXT;
            case 74, 75 -> EXTTextureCompressionS3TC.GL_COMPRESSED_RGBA_S3TC_DXT3_EXT;
            case 77, 78 -> EXTTextureCompressionS3TC.GL_COMPRESSED_RGBA_S3TC_DXT5_EXT;
            case 80 -> GL_COMPRESSED_RED_RGTC1;
            case 83 -> GL_COMPRESSED_RG_RGTC2;
            case 98, 99 -> GL_COMPRESSED_RGBA_BPTC_UNORM;
            default -> 0;
        };
        if (format == 0) {
            Logger.error("Unsupported DDS format in '" + path + "' (fourCC/dxgi: " + fourCC + "/" + dxgi + ")");
            return null;
        }
        int block = (dxgi == 71 || dxgi == 72 || dxgi == 80) ? 8 : 16;

        int id = glGenTextures();
        glBindTexture(GL_TEXTURE_2D, id);
        int w = width, h = height;
        long total = 0;
        for (int i = 0; i < mips; i++) {
            int size = Math.max(1, (w + 3) / 4) * Math.max(1, (h + 3) / 4) * block;
            glCompressedTexImage2D(GL_TEXTURE_2D, i, format, w, h, 0, buf.slice(offset, size));
            offset += size;
            total += size;
            w = Math.max(1, w / 2);
            h = Math.max(1, h / 2);
        }
        glTexParameteri(GL_TEXTURE_2D, GL_TEXTURE_MAX_LEVEL, mips - 1);
        applyFlags(mips == 1 ? flags | TEXTURE_NO_MIPMAP : flags); // no mips in file = don't sample them
        glBindTexture(GL_TEXTURE_2D, 0);

        return new Texture(id, width, height, GL_TEXTURE_2D, flags, path, total);
    }

    public Texture loadTexture(String path, int flags) {
        String key = path + "|" + flags;
        Texture cached = textureCache.get(key);
        if (cached != null) return cached;
        if (path.endsWith(".dds")) {
            Texture tex = loadDDS(path, flags);
            textureCache.put(key, tex);
            return tex;
        }

        boolean flipped = (flags & TEXTURE_FLIPPED) != 0;

        int[] width = new int[1], height = new int[1], channels = new int[1];
        stbi_set_flip_vertically_on_load(!flipped);
        ByteBuffer image = stbi_load(path, width, height, channels, 4);
        if (image == null) {
            Logger.error("Could not load texture '" + path + "': " + stbi_failure_reason());
            return null;
        }

        if ((flags & (TEXTURE_RECONSTRUCT_Z | TEXTURE_INVERT_GREEN)) != 0) {
            fixNormalPixels(image, width[0] * height[0], flags);
        }

        if ((flags & TEXTURE_FORCE_WHITE_R) != 0) {
            for (int i = 0; i < width[0] * height[0]; i++) image.put(i * 4, (byte) 255);
        }

        int id = uploadPixels(image, width[0], height[0], flags);
        stbi_image_free(image);

        Texture tex = new Texture(id, width[0], height[0], GL_TEXTURE_2D, flags, path, mipChainBytes(width[0], height[0], 4));
        textureCache.put(key, tex);
        return tex;
    }

    public Texture loadTexture(String key, ByteBuffer pixels, int width, int height, int flags) {
        Texture cached = textureCache.get(key);
        if (cached != null) return cached;
        if ((flags & (TEXTURE_RECONSTRUCT_Z | TEXTURE_INVERT_GREEN)) != 0) {
            fixNormalPixels(pixels, width * height, flags);
        }

        if ((flags & TEXTURE_FORCE_WHITE_R) != 0) {
            for (int i = 0; i < width * height; i++) pixels.put(i * 4, (byte) 255);
        }

        int id = uploadPixels(pixels, width, height, flags);
        Texture tex = new Texture(id, width, height, GL_TEXTURE_2D, flags, key, mipChainBytes(width, height, 4));
        textureCache.put(key, tex);
        return tex;
    }

    private void fixNormalPixels(ByteBuffer px, int count, int flags) {
        boolean reconstruct = (flags & TEXTURE_RECONSTRUCT_Z) != 0;
        boolean invertG = (flags & TEXTURE_INVERT_GREEN) != 0;
        for (int i = 0; i < count; i++) {
            int o = i * 4;
            float x = (px.get(o) & 0xFF) / 255f * 2f - 1f;
            float y = (px.get(o + 1) & 0xFF) / 255f * 2f - 1f;
            if (invertG) y = -y;
            px.put(o + 1, (byte) Math.round((y * 0.5f + 0.5f) * 255f));
            if (reconstruct) {
                float z = (float) Math.sqrt(Math.max(0f, 1f - x * x - y * y));
                px.put(o + 2, (byte) Math.round((z * 0.5f + 0.5f) * 255f));
            }
        }
    }

    public Texture loadEmptyTexture(int width, int height) {
        int id = glGenTextures();
        glBindTexture(GL_TEXTURE_2D, id);
        glTexImage2D(GL_TEXTURE_2D, 0, GL_RGBA, width, height, 0, GL_RGBA, GL_UNSIGNED_BYTE, (ByteBuffer) null);
        glTexParameteri(GL_TEXTURE_2D, GL_TEXTURE_MIN_FILTER, GL_LINEAR);
        glTexParameteri(GL_TEXTURE_2D, GL_TEXTURE_MAG_FILTER, GL_LINEAR);
        glTexParameteri(GL_TEXTURE_2D, GL_TEXTURE_WRAP_S, GL_CLAMP_TO_EDGE);
        glTexParameteri(GL_TEXTURE_2D, GL_TEXTURE_WRAP_T, GL_CLAMP_TO_EDGE);
        glBindTexture(GL_TEXTURE_2D, 0);
        return new Texture(id, width, height, GL_TEXTURE_2D, TEXTURE_NONE, null, (long) width * height * 4);
    }

    public Texture loadEmptyTexture3D(int width, int height, int depth) {
        int id = glGenTextures();
        glBindTexture(GL_TEXTURE_3D, id);
        glTexImage3D(GL_TEXTURE_3D, 0, GL_RGB16F, width, height, depth, 0, GL_RGB, GL_UNSIGNED_BYTE, (ByteBuffer) null);
        glTexParameteri(GL_TEXTURE_3D, GL_TEXTURE_MIN_FILTER, GL_LINEAR);
        glTexParameteri(GL_TEXTURE_3D, GL_TEXTURE_MAG_FILTER, GL_LINEAR);
        glTexParameteri(GL_TEXTURE_3D, GL_TEXTURE_WRAP_S, GL_CLAMP_TO_EDGE);
        glTexParameteri(GL_TEXTURE_3D, GL_TEXTURE_WRAP_T, GL_CLAMP_TO_EDGE);
        glTexParameteri(GL_TEXTURE_3D, GL_TEXTURE_WRAP_R, GL_CLAMP_TO_EDGE);
        glBindTexture(GL_TEXTURE_3D, 0);
        return new Texture(id, width, height, GL_TEXTURE_3D, TEXTURE_NONE, null, (long) width * height * depth * 6);
    }

    public Texture loadEmptyDepthCubeTexture(int width, int height) {
        int id = glGenTextures();
        glBindTexture(GL_TEXTURE_CUBE_MAP, id);
        for (int face = 0; face < 6; face++) {
            glTexImage2D(GL_TEXTURE_CUBE_MAP_POSITIVE_X + face, 0, GL_DEPTH_COMPONENT, width, height, 0, GL_DEPTH_COMPONENT, GL_FLOAT, (ByteBuffer) null);
        }
        glTexParameteri(GL_TEXTURE_CUBE_MAP, GL_TEXTURE_MIN_FILTER, GL_LINEAR);
        glTexParameteri(GL_TEXTURE_CUBE_MAP, GL_TEXTURE_MAG_FILTER, GL_LINEAR);
        glTexParameteri(GL_TEXTURE_CUBE_MAP, GL_TEXTURE_WRAP_S, GL_CLAMP_TO_EDGE);
        glTexParameteri(GL_TEXTURE_CUBE_MAP, GL_TEXTURE_WRAP_T, GL_CLAMP_TO_EDGE);
        glTexParameteri(GL_TEXTURE_CUBE_MAP, GL_TEXTURE_COMPARE_MODE, GL_COMPARE_REF_TO_TEXTURE);
        glTexParameteri(GL_TEXTURE_CUBE_MAP, GL_TEXTURE_COMPARE_FUNC, GL_LEQUAL);
        glBindTexture(GL_TEXTURE_CUBE_MAP, 0);
        return new Texture(id, width, height, GL_TEXTURE_CUBE_MAP, TEXTURE_NONE, null, (long) width * height * 4 * 6);
    }

    public Texture loadEmptyDepthTexture(int width, int height) {
        int id = glGenTextures();
        glBindTexture(GL_TEXTURE_2D, id);
        glTexImage2D(GL_TEXTURE_2D, 0, GL_DEPTH_COMPONENT, width, height, 0, GL_DEPTH_COMPONENT, GL_FLOAT, (ByteBuffer) null);
        glTexParameteri(GL_TEXTURE_2D, GL_TEXTURE_MIN_FILTER, GL_LINEAR);
        glTexParameteri(GL_TEXTURE_2D, GL_TEXTURE_MAG_FILTER, GL_LINEAR);
        glTexParameteri(GL_TEXTURE_2D, GL_TEXTURE_WRAP_S, GL_CLAMP_TO_EDGE);
        glTexParameteri(GL_TEXTURE_2D, GL_TEXTURE_WRAP_T, GL_CLAMP_TO_EDGE);
        glTexParameteri(GL_TEXTURE_2D, GL_TEXTURE_COMPARE_MODE, GL_COMPARE_REF_TO_TEXTURE);
        glTexParameteri(GL_TEXTURE_2D, GL_TEXTURE_COMPARE_FUNC, GL_LEQUAL);
        glBindTexture(GL_TEXTURE_2D, 0);
        return new Texture(id, width, height, GL_TEXTURE_2D, TEXTURE_NONE, null, (long) width * height * 4);
    }

    public void clearCache() {
        for (Texture tex : textureCache.values()) tex.delete();
        textureCache.clear();
    }

    public Texture getTexture(String key) { return textureCache.get(key); }

    private static long mipChainBytes(int w, int h, int bpp) {
        long total = 0;
        while (true) {
            total += (long) w * h * bpp;
            if (w == 1 && h == 1) break;
            w = Math.max(1, w / 2);
            h = Math.max(1, h / 2);
        }
        return total;
    }

    public static long getTotalGpuBytes() {return Texture.getTotalBytes();}
}