package org.sharkk2.sengine.core.systems.loaders;

import org.sharkk2.sengine.Engine;

public class AssetService {
    private final Engine engine;
    public final PrimitiveFactory primitives = new PrimitiveFactory();
    public final ModelLoader models;
    public final ScriptLoader scripts = new ScriptLoader();
    public final AudioLoader audio = new AudioLoader();
    public final TextureLoader textures;

    public AssetService(Engine engine) {
        this.engine = engine;
        textures = new TextureLoader(engine);
        models = new ModelLoader(engine, this);
    }

    public void clearCache() {
        scripts.clearCache();
        audio.clearCache();
        textures.clearCache();
    }

}
