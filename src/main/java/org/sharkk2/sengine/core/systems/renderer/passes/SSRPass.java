package org.sharkk2.sengine.core.systems.renderer.passes;

import org.joml.Matrix4f;
import org.sharkk2.sengine.Engine;
import org.sharkk2.sengine.Logger;
import org.sharkk2.sengine.core.classes.exceptions.FrameBufferException;
import org.sharkk2.sengine.core.systems.ShaderService;
import org.sharkk2.sengine.core.systems.renderer.FrameContext;
import org.sharkk2.sengine.core.systems.renderer.RenderPass;
import org.sharkk2.sengine.core.systems.renderer.RenderPrimitives;
import static org.lwjgl.opengl.GL43.*;

public class SSRPass extends RenderPass {
    private static final int SCENE_MIPS = 6;

    //todo: change where these come from

    private final ShaderService.Shader ssrShader;
    private final int copyFBO;
    private final int applyFBO;

    private int sceneCopyTex;

    private final RenderPrimitives.RenderPrimitive quad = RenderPrimitives.quad();
    private final Matrix4f invProj = new Matrix4f();
    private int width;
    private int height;


    public SSRPass(Engine engine) {
        super(engine, "ssr_Pass");
        this.width = (int) engine.getValue("res_width");
        this.height = (int) engine.getValue("res_height");

        ssrShader = engine.getShaderService().get("shaders/post/postVert.glsl", "shaders/ssr.glsl");
        copyFBO = glGenFramebuffers();
        applyFBO = glGenFramebuffers();
        create();
    }

    private void create() {
        sceneCopyTex = glGenTextures();
        glBindTexture(GL_TEXTURE_2D, sceneCopyTex);
        glTexStorage2D(GL_TEXTURE_2D, SCENE_MIPS, GL_RGB16F, width, height);
        glTexParameteri(GL_TEXTURE_2D, GL_TEXTURE_MIN_FILTER, GL_LINEAR_MIPMAP_LINEAR);
        glTexParameteri(GL_TEXTURE_2D, GL_TEXTURE_MAG_FILTER, GL_LINEAR);
        glTexParameteri(GL_TEXTURE_2D, GL_TEXTURE_WRAP_S, GL_CLAMP_TO_EDGE);
        glTexParameteri(GL_TEXTURE_2D, GL_TEXTURE_WRAP_T, GL_CLAMP_TO_EDGE);

        glBindFramebuffer(GL_FRAMEBUFFER, copyFBO);
        glFramebufferTexture2D(GL_FRAMEBUFFER, GL_COLOR_ATTACHMENT0, GL_TEXTURE_2D, sceneCopyTex, 0);
        if (glCheckFramebufferStatus(GL_FRAMEBUFFER) != GL_FRAMEBUFFER_COMPLETE) {
            Logger.error("Failed to init SSR scene copy framebuffer");
            throw new FrameBufferException("SSR copy FBO not complete D:");
        }
        glBindFramebuffer(GL_FRAMEBUFFER, 0);
    }

    @Override
    protected void onPass(FrameContext frameContext) {
        if (!engine.getIO("ssr")) return;
        glBindFramebuffer(GL_READ_FRAMEBUFFER, frameContext.defaultFrameBuffer);
        glReadBuffer(GL_COLOR_ATTACHMENT0);
        glBindFramebuffer(GL_DRAW_FRAMEBUFFER, copyFBO);
        glBlitFramebuffer(0, 0, width, height, 0, 0, width, height, GL_COLOR_BUFFER_BIT, GL_NEAREST);

        glBindTexture(GL_TEXTURE_2D, sceneCopyTex);
        glGenerateMipmap(GL_TEXTURE_2D);


        glBindFramebuffer(GL_FRAMEBUFFER, applyFBO);
        glFramebufferTexture2D(GL_FRAMEBUFFER, GL_COLOR_ATTACHMENT0, GL_TEXTURE_2D, frameContext.defaultColorTexture, 0);
        glViewport(0, 0, width, height);
        glDisable(GL_DEPTH_TEST);
        glDisable(GL_STENCIL_TEST);
        glEnable(GL_BLEND);
        glBlendFunc(GL_ONE, GL_ONE_MINUS_SRC_ALPHA);   // scene = out.rgb + scene * (1 - out.a)
        glBlendEquation(GL_FUNC_ADD);

        ssrShader.use();

        bindTexture(0, sceneCopyTex);
        bindTexture(1, frameContext.defaultDepthTexture);
        bindTexture(2, frameContext.data.getValueNumber("gbuffer.position").intValue());
        bindTexture(3, frameContext.data.getValueNumber("gbuffer.normal").intValue());
        bindTexture(4, frameContext.data.getValueNumber("gbuffer.material").intValue());
        bindTexture(5, frameContext.data.getValueNumber("gbuffer.albedo").intValue());
        ssrShader.setInt("sceneColor", 0);
        ssrShader.setInt("depthTex", 1);
        ssrShader.setInt("gPosition", 2);
        ssrShader.setInt("normalTex", 3);
        ssrShader.setInt("materialTex", 4);
        ssrShader.setInt("albedoTex", 5);


        ssrShader.setFloat("maxDistance", engine.getValue("ssr_dist"));
        ssrShader.setInt("maxSteps", (int)engine.getValue("ssr_steps"));
        ssrShader.setFloat("thickness",  engine.getValue("ssr_thickness"));
        ssrShader.setInt("binarySteps", (int)engine.getValue("ssr_binary"));
        ssrShader.setFloat("maxRoughness", engine.getValue("ssr_roughness"));
        ssrShader.setFloat("maxMip", SCENE_MIPS - 1);
        glBindVertexArray(quad.vao);
        glDrawArrays(GL_TRIANGLES, 0, 6);
        glBindVertexArray(0);

        glDisable(GL_BLEND);
    }

    private void bindTexture(int unit, int tex) {
        glActiveTexture(GL_TEXTURE0 + unit);
        glBindTexture(GL_TEXTURE_2D, tex);
    }

    @Override
    protected void onDestroy() {
      glDeleteTextures(sceneCopyTex);
      quad.destroy();
    }

    @Override
    protected void onReset() {
        this.width = (int) engine.getValue("res_width");
        this.height = (int) engine.getValue("res_height");
        glDeleteTextures(sceneCopyTex);
        create();
    }

    @Override
    protected String[] dependencies() {
        return new String[]{"forward_Pass"};
    }
}
