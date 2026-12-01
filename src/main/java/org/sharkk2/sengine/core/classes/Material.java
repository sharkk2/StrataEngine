package org.sharkk2.sengine.core.classes;

import org.joml.Vector3f;
import org.lwjgl.BufferUtils;
import org.sharkk2.sengine.core.classes.enums.MaterialTexture;

import java.nio.ByteBuffer;
import java.util.Arrays;

import static org.lwjgl.opengl.GL43.*;

public class Material {
    public Vector3f albedo = new Vector3f(1, 1, 1);
    public float roughness = 0.5f;
    public float metalness = 0.0f;
    public Vector3f emissive = new Vector3f(0, 0, 0);
    public float emissiveStrength = 1f;
    public float opacity = 1.0f;

    public boolean enabled = true;
    private boolean scannedAlbedo = false;
    private boolean albedoTransparent = false;
    public float alphaMaskThreshold = 0.5f;
    public boolean alphaCutout = false;
    private final Texture[] textures = new Texture[MaterialTexture.values().length];
    {Arrays.fill(textures, Texture.emptyTexture());}
    public Texture getTexture(MaterialTexture slot) {return textures[slot.ordinal()];}
    public boolean hasTexture(MaterialTexture slot) {return textures[slot.ordinal()].getID() != -1;}

    public void setTexture(MaterialTexture slot, Texture texture) {
        if (texture == null) texture = Texture.emptyTexture();
        Texture old = textures[slot.ordinal()];
        if (old.getID() == texture.getID()) return;
        textures[slot.ordinal()] = texture;
        if (slot == MaterialTexture.ALBEDO) {
            scannedAlbedo = false;
            albedoTransparent = false;
        }
    }


    public Texture getAlbedoTexture() { return getTexture(MaterialTexture.ALBEDO); }
    public void setAlbedoTexture(Texture texture) { setTexture(MaterialTexture.ALBEDO, texture); }
    public Texture getNormalTexture() { return getTexture(MaterialTexture.NORMAL); }
    public void setNormalTexture(Texture texture) { setTexture(MaterialTexture.NORMAL, texture); }
    public Texture getRoughnessTexture() { return getTexture(MaterialTexture.ROUGHNESS); }
    public void setRoughnessTexture(Texture texture) { setTexture(MaterialTexture.ROUGHNESS, texture); }
    public Texture getMetalnessTexture() { return getTexture(MaterialTexture.METALNESS); }
    public void setMetalnessTexture(Texture texture) { setTexture(MaterialTexture.METALNESS, texture); }
    public Texture getAoTexture() { return getTexture(MaterialTexture.AO); }
    public void setAoTexture(Texture texture) { setTexture(MaterialTexture.AO, texture); }
    public Texture getEmissiveTexture() { return getTexture(MaterialTexture.EMISSIVE); }
    public void setEmissiveTexture(Texture texture) { setTexture(MaterialTexture.EMISSIVE, texture); }
    public Texture getHeightTexture() { return getTexture(MaterialTexture.HEIGHT); }
    public void setHeightTexture(Texture texture) { setTexture(MaterialTexture.HEIGHT, texture); }
    public Texture getOpacityTexture() { return getTexture(MaterialTexture.OPACITY); }
    public void setOpacityTexture(Texture texture) { setTexture(MaterialTexture.OPACITY, texture); }
    public Texture getAlphaMaskTexture() { return getTexture(MaterialTexture.ALPHA_MASK); }
    public void setAlphaMaskTexture(Texture texture) { setTexture(MaterialTexture.ALPHA_MASK, texture); }

    public boolean isMasked() {
        return hasTexture(MaterialTexture.ALPHA_MASK) || alphaCutout;
    }

    public boolean isTransparent() {
        if (isMasked()) return false;
        if (scannedAlbedo || !hasTexture(MaterialTexture.ALBEDO)) {
            return opacity < 1.0f || hasTexture(MaterialTexture.OPACITY) || albedoTransparent;
        }

        int prevActiveUnit = glGetInteger(GL_ACTIVE_TEXTURE);
        glActiveTexture(GL_TEXTURE0);
        int prevBound = glGetInteger(GL_TEXTURE_BINDING_2D);
        glBindTexture(GL_TEXTURE_2D, getAlbedoTexture().getID());

        int alphaSize = glGetTexLevelParameteri(GL_TEXTURE_2D, 0, GL_TEXTURE_ALPHA_SIZE);
        if (alphaSize > 0) {
            int width = glGetTexLevelParameteri(GL_TEXTURE_2D, 0, GL_TEXTURE_WIDTH);
            int height = glGetTexLevelParameteri(GL_TEXTURE_2D, 0, GL_TEXTURE_HEIGHT);
            ByteBuffer pixels = BufferUtils.createByteBuffer(width * height * 4);
            glGetTexImage(GL_TEXTURE_2D, 0, GL_RGBA, GL_UNSIGNED_BYTE, pixels);
            for (int i = 3; i < pixels.limit(); i += 4) {
                if ((pixels.get(i) & 0xFF) < 255) {
                    albedoTransparent = true;
                    break;
                }
            }
        }
        glBindTexture(GL_TEXTURE_2D, prevBound);
        glActiveTexture(prevActiveUnit);
        scannedAlbedo = true;
        return opacity < 1.0f || hasTexture(MaterialTexture.OPACITY) || albedoTransparent;
    }

    public Material copy() {
        Material copy = new Material();
        copy.albedo = new Vector3f(this.albedo);
        copy.roughness = this.roughness;
        copy.metalness = this.metalness;
        copy.emissive = new Vector3f(this.emissive);
        copy.emissiveStrength = this.emissiveStrength;
        copy.opacity = this.opacity;

        for (MaterialTexture slot : MaterialTexture.values()) {
            copy.setTexture(slot, getTexture(slot));
        }

        copy.enabled = this.enabled;
        copy.alphaMaskThreshold = this.alphaMaskThreshold;
        copy.alphaCutout = this.alphaCutout;

        return copy;
    }

    @Override
    public String toString() {
        StringBuilder string = new StringBuilder("Material {\n" +
                "  albedo = " + (albedo != null ? String.format("[%.2f, %.2f, %.2f]", albedo.x, albedo.y, albedo.z) : "null") + ",\n" +
                "  roughness = " + roughness + ",\n" +
                "  metalness = " + metalness + ",\n" +
                "  emissive = " + (emissive != null ? String.format("[%.2f, %.2f, %.2f]", emissive.x, emissive.y, emissive.z) : "null") + ",\n" +
                "  emissiveStrength = " + emissiveStrength + ",\n" +
                "  opacity = " + opacity + ",\n" +
                "  alphaMaskThreshold = " + alphaMaskThreshold + ",\n" +
                "  alphaCutout = " + alphaCutout + "\n");

        for (MaterialTexture slot : MaterialTexture.values()) {
            string.append(" ").append(slot.name()).append(" = ").append(getTexture(slot).getID()).append(",\n");
        }
        return string.append("}").toString();
    }


    public int hash(boolean includeValues) {
        int result = 1;
        if (includeValues) {
            result = 31 * result + (albedo != null ? albedo.hashCode() : 0);
            result = 31 * result + Float.floatToIntBits(roughness);
            result = 31 * result + Float.floatToIntBits(metalness);
            result = 31 * result + (emissive != null ? emissive.hashCode() : 0);
            result = 31 * result + Float.floatToIntBits(emissiveStrength);
            result = 31 * result + Float.floatToIntBits(opacity);
        }

        for (Texture texture : textures) {result = 31 * result + texture.getID();}
        result = 31 * result + (enabled ? 1 : 0);
        result = 31 * result + (albedoTransparent ? 1:0);
        result = 31 * result + Float.floatToIntBits(alphaMaskThreshold);
        result = 31 * result + (alphaCutout ? 1 : 0);
        return result;
    }


}