package org.sharkk2.sengine.core.systems.renderer.passes;

import org.sharkk2.sengine.Engine;
import org.sharkk2.sengine.Logger;
import org.sharkk2.sengine.core.classes.Scene;
import org.sharkk2.sengine.core.classes.exceptions.FrameBufferException;
import org.sharkk2.sengine.core.systems.ShaderService;
import org.sharkk2.sengine.core.systems.renderer.FrameContext;
import org.sharkk2.sengine.core.systems.renderer.RenderPass;
import org.sharkk2.sengine.core.systems.renderer.RenderPrimitives;
import org.sharkk2.sengine.core.systems.renderer.Renderer;

import static org.lwjgl.glfw.GLFW.glfwGetTime;
import static org.lwjgl.opengl.GL43.*;

public class VolumetricPass extends RenderPass {
    private final int fbo;
    private int tex;
    private int width, height;
    private final RenderPrimitives.RenderPrimitive quad = RenderPrimitives.quad();
    private final ShaderService.Shader shader;

    public VolumetricPass(Engine engine) {
        super(engine, "volumetric_Pass");
        shader = engine.getShaderService().get("shaders/post/postVert.glsl", "shaders/volumetrics.glsl");
        fbo = glGenFramebuffers();
        create();
    }

    private void create() {
        width = Math.max(1, (int) engine.getValue("res_width") / 2);
        height = Math.max(1, (int) engine.getValue("res_height") / 2);
        tex = glGenTextures();
        glBindTexture(GL_TEXTURE_2D, tex);
        glTexStorage2D(GL_TEXTURE_2D, 1, GL_RGBA16F, width, height);
        glTexParameteri(GL_TEXTURE_2D, GL_TEXTURE_MIN_FILTER, GL_LINEAR);
        glTexParameteri(GL_TEXTURE_2D, GL_TEXTURE_MAG_FILTER, GL_LINEAR);
        glTexParameteri(GL_TEXTURE_2D, GL_TEXTURE_WRAP_S, GL_CLAMP_TO_EDGE);
        glTexParameteri(GL_TEXTURE_2D, GL_TEXTURE_WRAP_T, GL_CLAMP_TO_EDGE);

        glBindFramebuffer(GL_FRAMEBUFFER, fbo);
        glFramebufferTexture2D(GL_FRAMEBUFFER, GL_COLOR_ATTACHMENT0, GL_TEXTURE_2D, tex, 0);
        if (glCheckFramebufferStatus(GL_FRAMEBUFFER) != GL_FRAMEBUFFER_COMPLETE) {
            Logger.error("Failed to init volumetric framebuffer");
            throw new FrameBufferException("Volumetric FBO not complete D:");
        }
        glBindFramebuffer(GL_FRAMEBUFFER, 0);
    }


    @Override
    protected void onPass(FrameContext frameContext) {
       if (!engine.getIO("volumetric_lighting")) return;
       Scene.GlobalSceneLight gsl = engine.getSceneManager().getActiveScene().environment.globalLight;

       glBindFramebuffer(GL_FRAMEBUFFER, fbo);
       glViewport(0, 0, width, height);
       glDisable(GL_DEPTH_TEST);
       glDisable(GL_STENCIL_TEST);
       glDisable(GL_BLEND);
       shader.use();
       engine.getRenderer().uploadLight(shader, frameContext.mainCamera.getOwner().transform.getPosition(), frameContext.lights);
       glActiveTexture(GL_TEXTURE0);
       glBindTexture(GL_TEXTURE_2D, frameContext.defaultDepthTexture);
       shader.setInt("depthTex", 0);
       glActiveTexture(GL_TEXTURE1);
       glBindTexture(GL_TEXTURE_2D_ARRAY, gsl.shadowMap.depthTexture);
       shader.setInt("dlShadowMap", 1);

       shader.setInt("dlCascadeCount", gsl.shadowMap.layers);
       for (int i = 0; i < gsl.shadowMap.layers; i++) { //todo: precompute the strings to reduce allocs
           shader.setMat4("dlCascadeMatrices[" + i + "]", gsl.shadowMap.matrices[i]);
           shader.setFloat("dlCascadeSplits[" + i + "]", gsl.shadowMap.splits[i]);
       }

        shader.setVec3("dlDirection", gsl.direction);
        shader.setVec3("dlColor", gsl.color);
        shader.setFloat("dlVolumetricScale", gsl.volumetricScale);
        shader.setFloat("airDensity", engine.getValue("volumetrics_density"));
        shader.setFloat("airScatter", engine.getValue("volumetrics_scatter"));
        shader.setFloat("extinctionMul", engine.getValue("volumetrics_extinction"));
        shader.setFloat("dlAnisotropy", engine.getValue("volumetricsDirectional_anisotropy"));
        shader.setFloat("slAnisotropy", engine.getValue("volumetricsSpot_anisotropy"));
        shader.setFloat("plAnisotropy", engine.getValue("volumetricsPoint_anisotropy"));
        shader.setFloat("maxDist", engine.getValue("volumetrics_maxDist"));
        shader.setInt("steps", (int) engine.getValue("volumetrics_steps"));
        shader.setFloat("time", (float) (glfwGetTime() % 64.0)); // we dont

        Renderer r = engine.getRenderer();
        shader.setInt("volCount", r.volCount);
        for (int k = 0; k < r.volCount; k++) shader.setInt("volIndices[" + k + "]", r.volIdx[k]);
        glBindVertexArray(quad.vao);
        glDrawArrays(GL_TRIANGLES, 0, 6);
        glBindVertexArray(0);

        glBindFramebuffer(GL_FRAMEBUFFER, frameContext.defaultFrameBuffer);
        glViewport(0, 0, (int) engine.getValue("res_width"), (int) engine.getValue("res_height"));
        frameContext.data.setValue("volumetric.texture", tex);
    }

    @Override
    protected void onDestroy() {
        glDeleteTextures(tex);
        glDeleteFramebuffers(fbo);
        quad.destroy();
    }

    @Override
    protected void onReset() {
        glDeleteTextures(tex);
        create();
    }

    @Override
    protected String[] dependencies() {
        return new String[]{"ssr_Pass"};
    }
}
