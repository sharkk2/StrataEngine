package org.sharkk2.game.scenes;

import org.sharkk2.sengine.Engine;
import org.sharkk2.game.PlayerController;
import org.sharkk2.sengine.core.Helpers;
import org.sharkk2.sengine.core.classes.*;
import org.sharkk2.sengine.core.classes.enums.AudioType;
import org.sharkk2.sengine.core.classes.enums.InputType;
import org.sharkk2.sengine.core.classes.enums.SkyWeather;
import static org.sharkk2.sengine.core.systems.loaders.TextureLoader.*;
import org.sharkk2.sengine.core.systems.components.*;
import org.sharkk2.sengine.core.systems.lua.LuaScript;

import static org.lwjgl.glfw.GLFW.*;

public class TerrainScene extends Scene {
    public TerrainScene(Engine engine, String sceneName) {
        super(engine, sceneName);
    }

    GameObject human;
    @Override
    protected void onLoad() {
        environment.sky.moonTexture = engine.getAssetService().textures.loadTexture("assets/textures/moon.png", TEXTURE_BLENDED);
        environment.sky.weather = SkyWeather.CLOUDY;

        LightComponent flashlight = new LightComponent(LightComponent.LightType.SPOT_LIGHT);
        flashlight.spotLightInnerCutoff = 0.982f;
        flashlight.spotLightOuterCutoff = 0.935f;
        flashlight.intensity = 25.0f;
        flashlight.range = 100;
        flashlight.castShadow = true;
        flashlight.lightCookieTex = engine.getAssetService().textures.loadTexture("assets/textures/flashlightCookie3.jpg", TEXTURE_BLENDED);
        flashlight.offset.set(-0.4f, -0.5f, 0.09f);
        GameObject player = new GameObject(engine);
        player.setName("player");
        player.attachComponent(engine.getAssetService().primitives.cube());
        player.transform.scale(1, 2.5f, 1);
        player.transform.transformPos(10, 1, 0);
        CameraComponent cam = new CameraComponent();
        player.cascade(ModelComponent.class, (mc) -> {
            flashlight.addShadowExclusion(mc);
            cam.invisibleModels.add(mc);
            mc.getOwner().attachComponent(new ColliderComponent(mc));
        });

        setPrimaryCamera(cam);
        player.attachComponent(cam);
        cam.name = "niggacam";
        player.attachComponent(new PlayerController());
        player.attachComponent(flashlight);

        engine.getInputService().setMapping("toggleFlash", InputType.KEYBOARD, GLFW_KEY_F);
        engine.getInputService().setMapping("focusFlash", InputType.MOUSE, GLFW_MOUSE_BUTTON_RIGHT);

        LuaScript flashlightScript = engine.getAssetService().scripts.loadLuaScript("flashScript", "src/main/java/org/sharkk2/game/scripts/flashlight.lua");
        flashlightScript.passObject(flashlight, "flashlight");
        flashlightScript.passObject(cam, "cam");
        flashlightScript.enableHotReloads(true, engine);
        flashlightScript.suppressErrors = true;
        player.attachComponent(new ScriptComponent(flashlightScript));
        addObject(player);

        GameObject backpack = engine.getAssetService().models.getModel("backpack");
        backpack.transform.position(5,3,0);
        backpack.attachComponent(new ScriptComponent((ctx) -> backpack.transform.transformRotation(0, 15 * engine.getDeltaTime(), 0)));
        backpack.setName("backpack");
        addObject(backpack);

        GameObject box = new GameObject(engine);
        box.transform.scale(1000, 1, 1000);
        box.transform.transformPos(0, -2, 0);
        ModelComponent mc = engine.getAssetService().primitives.cube();
        box.attachComponent(new ColliderComponent(mc));

        mc.material.roughness = 1;
        Texture gridTex = engine.getAssetService().textures.loadTexture("assets/textures/grid.png", TEXTURE_REPEATED | TEXTURE_BLENDED);
        mc.material.setAlbedoTexture(gridTex);
        mc.uvs = Helpers.tileCubeUVs(mc.uvs, box.transform.getDepth(), box.transform.getHeight(), box.transform.getDepth(), 1);
        box.attachComponent(mc);

        addObject(box);

        GameObject object = new GameObject(engine);
        ModelComponent omc = engine.getAssetService().primitives.cube();
        omc.material.albedo.set(0,0,1);
        omc.material.emissiveStrength = 3;
        omc.material.emissive.set(0,0,1);
        object.attachComponent(omc);

        AudioComponent audio = new AudioComponent(engine.getAssetService().audio.loadAudioFile("assets/audio/sound-mono.wav"));
        audio.looping = true;
        audio.playing = true;
        audio.type = AudioType.DIRECTED_AUDIO;
        audio.innerConeAngle = 70;
        audio.outerConeAngle = 180;
        audio.maxDistance = 10;
        object.attachComponent(audio);
        object.transform.transformPos(0, 1, 2);


        LuaScript luaScript = engine.getAssetService().scripts.loadLuaScript("testScript", "src/main/java/org/sharkk2/game/scripts/ewwlua.lua");
        luaScript.enableHotReloads(true, engine);

        ScriptComponent script = new ScriptComponent(luaScript);
        object.attachComponent(script);


        addObject(object);

        GameObject listenerr = new GameObject(engine);
        listenerr.transform.position(0, 1, 10);
        ModelComponent lmc = engine.getAssetService().primitives.sphere(32, 32);
        lmc.material.albedo.set(0,1,0);
        lmc.material.emissive.set(0,1,0);
        lmc.material.emissiveStrength = 3;
        LightComponent lighttt = new LightComponent(LightComponent.LightType.POINT_LIGHT);
        lighttt.addShadowExclusion(lmc);
        lighttt.color.set(0,1,0);
        listenerr.attachComponent(lighttt);
        listenerr.attachComponent(lmc);
        addObject(listenerr);

        AudioListener listener = new AudioListener(engine, listenerr);
        engine.getAudioService().setListener(listener);

        GameObject crab = engine.getAssetService().models.getModel("crab");
        addObject(crab);
        crab.transform.position(41, 3, 45);
        AnimationComponent animation = new AnimationComponent(engine.getAssetService().models.getAnimations("crab"));
        crab.attachComponent(animation);
        animation.animationSpeed = 3;
        animation.play("Dance");

        GameObject phoenix = engine.getAssetService().models.getModel("phoenix");
        phoenix.transform.position(41, 15, 45);
        phoenix.transform.scale(0.01f);
        phoenix.transform.rotate(-90f, 0, 0);



        phoenix.cascade(ModelComponent.class, (model) -> model.material.emissiveStrength = 3);
        AnimationComponent animation2 = new AnimationComponent(engine.getAssetService().models.getAnimations("phoenix"));
        phoenix.attachComponent(animation2);
        addObject(phoenix);

        GameObject city = engine.getAssetService().models.getModel("city");
        city.transform.position(41, 25, 45);
        addObject(city);

      /*  for (int i = 0; i<50; i++) {
            for (int j=0; j<50; j++) {
                GameObject obj = new GameObject(engine);
                ModelComponent model = engine.getAssetLoader().primitives.cube();
                obj.attachComponent(model);
                obj.transform.position(i, 30, j);
                addObject(obj);

            }
        } */
    }



    @Override
    protected void onTick() {
      /*  List<GameObject> backpacks = getObjectsByName("backpack");
        if (!backpacks.isEmpty()) {
            logHierarchy(backpacks.getFirst());
        }*/

    }

    @Override
    protected void onDestroy() {

    }
}
