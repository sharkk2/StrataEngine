package org.sharkk2.sengine.core.systems.renderer.passes;

import org.joml.Vector2f;
import org.sharkk2.sengine.Engine;
import org.sharkk2.sengine.Logger;
import org.sharkk2.sengine.core.Helpers;
import org.sharkk2.sengine.core.classes.Texture;
import org.sharkk2.sengine.core.classes.exceptions.FrameBufferException;
import org.sharkk2.sengine.core.systems.ShaderService;
import org.sharkk2.sengine.core.systems.components.CameraComponent;
import org.sharkk2.sengine.core.systems.renderer.FrameContext;
import org.sharkk2.sengine.core.systems.renderer.RenderPass;
import org.sharkk2.sengine.core.systems.renderer.RenderPrimitives;
import org.w3c.dom.Text;

import static org.lwjgl.glfw.GLFW.glfwGetTime;
import static org.lwjgl.opengl.GL43.*;

public class PostProcessingPass extends RenderPass {
    private int width; // refactor this bs
    private int height;
    private final Texture dummyTex;
    private final RenderPrimitives.RenderPrimitive quad = RenderPrimitives.quad();
    private final ShaderService.Shader shader;
    private int fbo;
    private int colorTex;

    public PostProcessingPass(Engine engine) {
        super(engine, "postprocessing_Pass");

        this.width = (int) engine.getValue("res_width");
        this.height = (int) engine.getValue("res_height");
        shader = engine.getShaderService().get("shaders/post/postVert.glsl", "shaders/post/postFrag.glsl");
        dummyTex = engine.getAssetService().textures.loadEmptyTexture3D(width, height, 1);
        create();
    }

    private void create() {
        fbo = glGenFramebuffers();
        glBindFramebuffer(GL_FRAMEBUFFER, fbo);
        colorTex = glGenTextures();
        glBindTexture(GL_TEXTURE_2D, colorTex);
        glTexImage2D(GL_TEXTURE_2D, 0, GL_RGB, width, height, 0, GL_RGB, GL_UNSIGNED_BYTE, 0);
        glTexParameteri(GL_TEXTURE_2D, GL_TEXTURE_MIN_FILTER, GL_LINEAR);
        glTexParameteri(GL_TEXTURE_2D, GL_TEXTURE_MAG_FILTER, GL_LINEAR);
        glTexParameteri(GL_TEXTURE_2D, GL_TEXTURE_WRAP_S, GL_CLAMP_TO_EDGE);
        glTexParameteri(GL_TEXTURE_2D, GL_TEXTURE_WRAP_T, GL_CLAMP_TO_EDGE);
        glFramebufferTexture2D(GL_FRAMEBUFFER, GL_COLOR_ATTACHMENT0, GL_TEXTURE_2D, colorTex, 0);
        if (glCheckFramebufferStatus(GL_FRAMEBUFFER) != GL_FRAMEBUFFER_COMPLETE) {
            Logger.error("Failed to init post-process framebuffer");
            throw new FrameBufferException("Post-process FBO not complete D:");
        }
    }

    @Override
    protected void onPass(FrameContext frameContext) {
        glBindFramebuffer(GL_FRAMEBUFFER, fbo);
        glViewport(0, 0, width, height);
        glDisable(GL_DEPTH_TEST);
        glClear(GL_COLOR_BUFFER_BIT);
        CameraComponent cam = engine.getSceneManager().getActiveScene().getPrimaryCamera();

        shader.use();
        shader.setFloat("exposure", cam.exposure);
        shader.setFloat("saturation", engine.getValue("saturation"));
        shader.setFloat("gamma", engine.getValue("gamma"));
        shader.setInt("useHDR", engine.getIO("hdr") ? 1:0);
        shader.setInt("applyACES", engine.getIO("apply_aces") ? 1:0);
        shader.setInt("AAMode", engine.getRenderer().AAMode.ordinal());
        shader.setFloat("bloomStrength", engine.getValue("bloom_strength"));

        glActiveTexture(GL_TEXTURE0);
        glBindTexture(GL_TEXTURE_2D, frameContext.defaultColorTexture);
        shader.setInt("screenTexture", 0);
        glActiveTexture(GL_TEXTURE1);
        glBindTexture(GL_TEXTURE_2D, frameContext.defaultDepthTexture);
        shader.setInt("depthTexture", 1);
        boolean bloomEnabled = engine.getIO("bloom");
        shader.setInt("useBloom", bloomEnabled ? 1 : 0);
        int bloomTex = frameContext.data.getValueNumber("bloom.bloomTexture").intValue();
        if (bloomEnabled && bloomTex != -1) {
            glActiveTexture(GL_TEXTURE3);
            glBindTexture(GL_TEXTURE_2D, bloomTex);
            shader.setInt("bloomTexture", 3);
        }

        boolean hasLUT = frameContext.mainCamera.getColorGradingLUT().getID() != -1;
        boolean gradingActive = engine.getIO("color_grading") && hasLUT;
        shader.setInt("useColorGrading", gradingActive ? 1 : 0);
        if (gradingActive) {
            frameContext.mainCamera.getColorGradingLUT().bind(4);
        } else {
            dummyTex.bind(4);
        }
        shader.setInt("lutTexture", 4);

        boolean lensDirt = frameContext.mainCamera.getLensDirtTexture().getID() != -1 && engine.getIO("lens_dirt") && engine.getIO("bloom");
        shader.setInt("useLensDirt", lensDirt?1:0);
        shader.setFloat("lensDirtIntensity", engine.getValue("lens_dirt.intensity"));
        if (lensDirt) {
            frameContext.mainCamera.getLensDirtTexture().bind(5);
            shader.setInt("lensDirtTexture", 5);
        }

        glActiveTexture(GL_TEXTURE6);
        glBindTexture(GL_TEXTURE_2D, frameContext.data.getValueNumber("gbuffer.position").intValue());
        shader.setInt("gPosition", 6);

        if (engine.getIO("volumetric_lighting")) {
            glActiveTexture(GL_TEXTURE7);
            glBindTexture(GL_TEXTURE_2D, frameContext.data.getValueNumber("volumetric.texture").intValue());
            shader.setInt("volumetricTexture", 7);
            shader.setInt("useVolumetrics", 1);
        }  else {
            shader.setInt("useVolumetrics", 0);
        }


        shader.setInt("gammaCorrect", engine.getIO("gamma_correct") ? 1:0);

        shader.setFloat("focusRange", cam.focusRange);
        shader.setFloat("focusNearFalloff", cam.focusNearFalloff);
        shader.setFloat("focusFarFalloff", cam.focusFarFalloff);
        shader.setFloat("focusDist", cam.focusDistance);
        shader.setFloat("maxCocPixels", cam.focusStrength);
        shader.setFloat("vignette", cam.vignette);
        shader.setBoolean("DoFEnabled", cam.depthOfField);


        glBindVertexArray(quad.vao);
        glDrawArrays(GL_TRIANGLES, 0, 6);
        glBindFramebuffer(GL_READ_FRAMEBUFFER, fbo);
        if (engine.isDevMode()) {
            glBindFramebuffer(GL_DRAW_FRAMEBUFFER, frameContext.defaultFrameBuffer);
            glBlitFramebuffer(0, 0, width, height, 0, 0, width, height, GL_COLOR_BUFFER_BIT, GL_NEAREST);
        } else {
            glBindFramebuffer(GL_DRAW_FRAMEBUFFER, 0);
            glBlitFramebuffer(0, 0, width, height, 0, 0, engine.getWindowWidth(), engine.getWindowHeight(), GL_COLOR_BUFFER_BIT, GL_LINEAR);
        }
        glEnable(GL_DEPTH_TEST);


    }

    @Override
    protected void onDestroy() {
      quad.destroy();
      glDeleteFramebuffers(fbo);
      glDeleteTextures(colorTex);
    }

    @Override
    protected void onReset() {
        glDeleteFramebuffers(fbo);
        glDeleteTextures(colorTex);
        create();
    }

    @Override
    protected String[] dependencies() {
        return new String[]{"bloom_Pass", "volumetric_Pass"};
    }
}
