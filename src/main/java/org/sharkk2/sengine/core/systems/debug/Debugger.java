package org.sharkk2.sengine.core.systems.debug;

import org.joml.Quaternionf;
import org.joml.Vector3f;
import org.sharkk2.sengine.Engine;
import org.sharkk2.sengine.Logger;
import org.sharkk2.sengine.core.Profiler;
import org.sharkk2.sengine.core.classes.Bounds;
import org.sharkk2.sengine.core.classes.GameObject;
import org.sharkk2.sengine.core.classes.Texture;
import org.sharkk2.sengine.core.classes.enums.RenderMethod;
import org.sharkk2.sengine.core.classes.exceptions.EngineInitException;
import org.sharkk2.sengine.core.systems.ShaderService;
import org.sharkk2.sengine.core.systems.components.CameraComponent;
import org.sharkk2.sengine.core.systems.components.LightComponent;
import org.sharkk2.sengine.core.systems.components.ModelComponent;
import org.sharkk2.sengine.core.systems.renderer.RenderPrimitives;
import org.sharkk2.sengine.core.systems.renderer.Renderer;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

import static org.lwjgl.opengl.GL43.*;
import static org.sharkk2.sengine.core.systems.loaders.TextureLoader.TEXTURE_NONE;

public class Debugger {
    // todo: design a visualization system that's universal, clean and structured instead of this crap here

    private final Engine engine;
    private final Map<Bounds, GameObject> boundsObjects = new HashMap<>();
    private final Map<GameObject, GameObject> directionObjects = new HashMap<>();
    private final Map<UUID, GameObject> visualizedLights = new HashMap<>();
    private final RenderPrimitives.RenderPrimitive overlayQuad = RenderPrimitives.quad();
    private int overlaySampler = -1;


    public Debugger(Engine engine) {
        this.engine = engine;
    }

    public void beginTimer() {
        Profiler.beginProfiling("debugger_SingleTimer");
    }

    /**Returns timer value in millisecond*/
    public float endTimer() {
        return Profiler.endProfiling("debugger_SingleTimer", false);
    }

    public void destroyVisualization(LightComponent light) {visualizedLights.remove(light.getID());}

    public void visualizeLight(LightComponent light) {
        if (!engine.initialized) {throw new EngineInitException("Engine is not initialized!");}
        if (visualizedLights.containsKey(light.getID())) {
            GameObject lightObject = visualizedLights.get(light.getID());
                CameraComponent cam = engine.getSceneManager().getActiveScene().getPrimaryCamera();
                if (cam == null) return;
                Vector3f camPos = cam.getOwner().transform.getPosition();
                float dx = camPos.x - lightObject.transform.getX();
                float dz = camPos.z - lightObject.transform.getZ();
                float yaw = (float)Math.toDegrees(Math.atan2(dx, dz)) + 180f;
                lightObject.transform.rotate(lightObject.transform.getPitch(), yaw, lightObject.transform.getRoll());
                lightObject.transform.position(light.getOwner().transform.getPosition());

            engine.getRenderer().renderObject(lightObject);
            return;
        }

        Texture spriteTex = engine.getAssetService().textures.loadTexture("assets/textures/lightSprite.png", TEXTURE_NONE);
        ModelComponent billboard = engine.getAssetService().primitives.plane();
        billboard.material.setAlbedoTexture(spriteTex);
        billboard.name = "debug_billboard";
        billboard.material.enabled = false;
        billboard.frustumCulled = false;
        billboard.setRenderMethod(RenderMethod.RENDER_DEFERRED);

        GameObject object = new GameObject(engine);
        object.attachComponent(billboard);
        visualizedLights.put(light.getID(), object);
    }

    public void visualizeBounds(Bounds bounds) {
        GameObject boundsobj = boundsObjects.get(bounds);
        if (boundsobj == null) {
            boundsobj = new GameObject(engine);
            ModelComponent mc = engine.getAssetService().primitives.wireframeBox();
            boundsobj.attachComponent(mc);
            mc.setRenderMethod(RenderMethod.RENDER_FORWARD);
            mc.frustumCulled = false;
            boundsObjects.put(bounds, boundsobj);
        }

        boundsobj.transform.scale(bounds.obbHalfExtents.x * 2, bounds.obbHalfExtents.y * 2, bounds.obbHalfExtents.z * 2);
        boundsobj.transform.position(bounds.worldCenter.x, bounds.worldCenter.y, bounds.worldCenter.z);
        boundsobj.transform.rotate(new Quaternionf().setFromNormalized(bounds.obbAxes));
        engine.getRenderer().renderObject(boundsobj);
    }


    public void visualizeDirection(GameObject targetObj, float lineLength) {
        if (targetObj == null) return;
        GameObject lineObj = directionObjects.get(targetObj);
        if (lineObj == null) {
            lineObj = new GameObject(engine);
            ModelComponent mc = engine.getAssetService().primitives.line();
            mc.material.albedo.set(1, 0, 0);
            mc.material.emissiveStrength = 2f;
            mc.frustumCulled = false;
            mc.setRenderMethod(RenderMethod.RENDER_FORWARD);
            lineObj.attachComponent(mc);
            directionObjects.put(targetObj, lineObj);
        }


        lineObj.transform.position(targetObj.transform.getPosition());
        lineObj.transform.rotate(targetObj.transform.getDirection());
        lineObj.transform.scale(1.0f, 1.0f, lineLength);
        engine.getRenderer().renderObject(lineObj);

    }


    public void logHierarchy(GameObject obj) {
        Logger.info("Object: " + obj.getName());
        if (obj.hasComponent(ModelComponent.class)) {
            Logger.info(obj.getComponent(ModelComponent.class).material.toString());
        }

        if (obj.children != null) {
            for (GameObject child : obj.children) {
                logHierarchy(child);
            }
        }
    }

    public void render2DTextureOverlay(int texture) {
        if (texture == -1) return;
        glBindFramebuffer(GL_FRAMEBUFFER, 0);
        glClear(GL_COLOR_BUFFER_BIT | GL_DEPTH_BUFFER_BIT);

        ShaderService.Shader overlayShader = engine.getShaderService().get("shaders/lighting/lightingVert.glsl", "shaders/debug/debugOverlay.glsl");
        if (overlaySampler == -1) {
            overlaySampler = glGenSamplers();
            glSamplerParameteri(overlaySampler, GL_TEXTURE_COMPARE_MODE, GL_NONE);
            glSamplerParameteri(overlaySampler, GL_TEXTURE_MIN_FILTER, GL_NEAREST);
            glSamplerParameteri(overlaySampler, GL_TEXTURE_MAG_FILTER, GL_NEAREST);
            glSamplerParameteri(overlaySampler, GL_TEXTURE_WRAP_S, GL_CLAMP_TO_EDGE);
            glSamplerParameteri(overlaySampler, GL_TEXTURE_WRAP_T, GL_CLAMP_TO_EDGE);
        }
        boolean depthWasEnabled = glIsEnabled(GL_DEPTH_TEST);
        glDisable(GL_DEPTH_TEST);
        glActiveTexture(GL_TEXTURE0);
        glBindTexture(GL_TEXTURE_2D, texture);
        glBindSampler(0, overlaySampler);
        overlayShader.use();
        overlayShader.setInt("uOverlayTex", 0);
        overlayQuad.bind();
        overlayQuad.draw();
        glBindSampler(0, 0);
        if (depthWasEnabled) glEnable(GL_DEPTH_TEST);
    }
}
