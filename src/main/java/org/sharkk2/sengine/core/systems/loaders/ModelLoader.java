package org.sharkk2.sengine.core.systems.loaders;

import org.joml.Matrix4f;
import org.joml.Quaternionf;
import org.joml.Vector3f;
import org.lwjgl.BufferUtils;
import org.lwjgl.assimp.*;
import org.lwjgl.system.MemoryStack;
import org.sharkk2.sengine.Engine;
import org.sharkk2.sengine.Logger;
import org.sharkk2.sengine.core.classes.*;
import org.sharkk2.sengine.core.classes.enums.MaterialTexture;
import org.sharkk2.sengine.core.classes.exceptions.AssetNotFoundException;
import org.sharkk2.sengine.core.systems.components.ModelComponent;

import java.nio.ByteBuffer;
import java.nio.FloatBuffer;
import java.nio.IntBuffer;
import java.util.*;

import static org.lwjgl.assimp.Assimp.*;
import static org.lwjgl.stb.STBImage.*;
import static org.sharkk2.sengine.core.systems.loaders.TextureLoader.*;

public class ModelLoader {
    private final Engine engine;
    private final AssetService assetService;
    private final Map<String, CachedModel> modelCache = new HashMap<>();
    private  ModelImportOptions importOptions = ModelImportOptions.defaults();

    ModelLoader(Engine engine, AssetService as) {
        this.engine=engine;
        this.assetService = as;
    }

    static class CachedMesh {
        float[] vertices, normals, uvs;
        int[] indices;
        int[] boneIds;
        float[] boneWeights;
        Material material = new Material();
    }

    record CachedModel(CachedNode root, String directory, boolean flipUVs, Joint skeleton, List<Animation> animations) {}

    static class CachedNode {
        String name;
        Matrix4f localTransform = new Matrix4f();
        List<CachedMesh> meshes = new ArrayList<>();
        List<CachedNode> children = new ArrayList<>();
    }

    public enum SpecularMapMode {METALNESS, PACKED_ORM, PACKED_ORM_NO_AO, IGNORE}
    public enum NormalMapEncoding {RGB, RG_RECONSTRUCT_Z}
    public record ModelImportOptions(
            boolean optimizeMeshes,
            boolean flipUVs,
            SpecularMapMode specularMap,
            NormalMapEncoding normalEncoding,
            boolean invertNormalGreen   // DirectX-style
    ) {
        public static ModelImportOptions defaults() {
            return new ModelImportOptions(true, false, SpecularMapMode.METALNESS, NormalMapEncoding.RGB, false);
        }
    }



    public Set<String> getLoadedModels() {return modelCache.keySet();}

    public void loadModel(String path, String id) {loadModel(path, id, ModelImportOptions.defaults());}
    public void loadModel(String path, String id, boolean optimize) {
        loadModel(path, id, new ModelImportOptions(optimize, false, SpecularMapMode.METALNESS, NormalMapEncoding.RGB, false));
    }
    public void loadModel(String path, String id, ModelImportOptions options) {
        this.importOptions = options;
        long time = System.currentTimeMillis();
        if (modelCache.containsKey(id)) {
            Logger.warning("Asset (" + id + ") is already loaded");
            return;
        }

        int flags = aiProcess_Triangulate | aiProcess_GenSmoothNormals | aiProcess_JoinIdenticalVertices | aiProcess_LimitBoneWeights;
        if (options.optimizeMeshes) flags = flags | aiProcess_OptimizeMeshes;
        AIScene aiScene = aiImportFile(path, flags);

        if (aiScene == null || (aiScene.mFlags() & AI_SCENE_FLAGS_INCOMPLETE) != 0 || aiScene.mRootNode() == null) {
            Logger.error("Failed to load '" + path + "': " + aiGetErrorString());
            return;
        }

        int lastSlash = Math.max(path.lastIndexOf('/'), path.lastIndexOf('\\'));
        String directory = (lastSlash >= 0) ? path.substring(0, lastSlash + 1) : "";
        int lastDot = path.lastIndexOf('.');
        String ext = (lastDot >= 0) ? path.substring(lastDot).toLowerCase() : "";
        boolean flip = ext.equals(".gltf") || ext.equals(".glb") || options.flipUVs;

        boolean hasSkeleton = aiScene.mNumAnimations() > 0;
        if (!hasSkeleton && aiScene.mMeshes() != null) {
            for (int i = 0; i < aiScene.mNumMeshes(); i++) {
                if (AIMesh.create(aiScene.mMeshes().get(i)).mNumBones() > 0) {
                    hasSkeleton = true;
                    break;
                }
            }
        }

        Joint skeleton = null;
        Map<String, Joint> jointsByName = null;
        List<Animation> animations = new ArrayList<>();
        if (hasSkeleton) {
            jointsByName = new HashMap<>();
            skeleton = buildJointHierarchy(aiScene.mRootNode(), jointsByName);
            animations = extractAnimations(aiScene, jointsByName, skeleton);
        }

        CachedModel cachedModel = new CachedModel(new CachedNode(), directory, options.flipUVs, skeleton, animations);
        try {
            processNode(aiScene.mRootNode(), aiScene, cachedModel.root(), directory, flip, id, jointsByName);
        } finally {aiReleaseImport(aiScene);}

        modelCache.put(id, cachedModel);
        Logger.info("Loaded model asset '" + id + "' from: [" + path + "] (took " + Math.round(System.currentTimeMillis() - time) + "ms)");

    }

    public GameObject getModel(String id) {return getModel(id, false);}

    public GameObject getModel(String id, boolean clearCache) {
        CachedModel cachedModel = modelCache.get(id);
        if (cachedModel == null) {
            Logger.error("Couldn't find an asset with ID (" + id + ")");
            throw new AssetNotFoundException("Couldn't find asset: " + id);
        }
        GameObject obj =  engine.getThreadService().runMainThreadBlocking(() -> buildGameObject(cachedModel.root));
        if (clearCache) modelCache.remove(id);
        return obj;
    }

    private Joint buildJointHierarchy(AINode aiNode, Map<String, Joint> jointsByName) {
        Matrix4f localTransform = convert(aiNode.mTransformation());
        Joint joint = new Joint(jointsByName.size(), aiNode.mName().dataString(), localTransform);
        jointsByName.put(joint.name, joint);

        if (aiNode.mChildren() != null) {
            for (int i = 0; i < aiNode.mNumChildren(); i++) {
                joint.children.add(buildJointHierarchy(AINode.create(aiNode.mChildren().get(i)), jointsByName));
            }
        }
        return joint;
    }

    private Matrix4f convert(AIMatrix4x4 t) {
        return new Matrix4f(
                t.a1(), t.b1(), t.c1(), t.d1(),
                t.a2(), t.b2(), t.c2(), t.d2(),
                t.a3(), t.b3(), t.c3(), t.d3(),
                t.a4(), t.b4(), t.c4(), t.d4()
        );
    }


    private GameObject buildGameObject(CachedNode node) {
        GameObject go = new GameObject(engine);
        go.setName(node.name);

        Vector3f pos = new Vector3f();
        Quaternionf rot = new Quaternionf();
        Vector3f scale = new Vector3f();
        node.localTransform.getTranslation(pos);
        node.localTransform.getUnnormalizedRotation(rot);
        node.localTransform.getScale(scale);

        go.transform.position(pos);
        go.transform.scale(scale);
        go.transform.rotate(rot);
        if (node.meshes.size() == 1) {
            go.attachComponent(createModelComponent(node.meshes.get(0)));
        } else if (node.meshes.size() > 1) {
            for (int i = 0; i < node.meshes.size(); i++) {
                GameObject meshChild = new GameObject(engine);
                meshChild.setName(node.name + "_mesh_" + i);
                meshChild.attachComponent(createModelComponent(node.meshes.get(i)));
                go.addChild(meshChild);
            }
        }

        for (CachedNode childNode : node.children) {
            go.addChild(
                    engine.getThreadService().runMainThreadBlocking(()->buildGameObject(childNode))
            );
        }
        return go;
    }

    private ModelComponent createModelComponent(CachedMesh cachedData) {
        ModelComponent mc = new ModelComponent(cachedData.vertices, cachedData.normals, cachedData.uvs, cachedData.indices, cachedData.boneIds, cachedData.boneWeights);
        mc.material = cachedData.material;
        return mc;
    }

    public Joint getSkeleton(String id) {
        CachedModel cachedModel = modelCache.get(id);
        return cachedModel != null ? cachedModel.skeleton() : null;
    }

    public List<Animation> getAnimations(String id) {
        CachedModel cachedModel = modelCache.get(id);
        return cachedModel != null ? cachedModel.animations() : Collections.emptyList();
    }

    private void processNode(AINode aiNode, AIScene aiScene, CachedNode outNode, String directory, boolean flipUVs, String id, Map<String, Joint> joints) {
        outNode.name = aiNode.mName().dataString();

        AIMatrix4x4 t = aiNode.mTransformation();
        outNode.localTransform.set(
                t.a1(), t.b1(), t.c1(), t.d1(),
                t.a2(), t.b2(), t.c2(), t.d2(),
                t.a3(), t.b3(), t.c3(), t.d3(),
                t.a4(), t.b4(), t.c4(), t.d4()
        );

        if (aiNode.mMeshes() != null) {
            IntBuffer meshIndices = aiNode.mMeshes();
            for (int i = 0; i < aiNode.mNumMeshes(); i++) {
                AIMesh aiMesh = AIMesh.create(aiScene.mMeshes().get(meshIndices.get(i)));
                outNode.meshes.add(processMesh(aiMesh, aiScene, directory, flipUVs, id, joints));
            }
        }

        if (aiNode.mChildren() != null) {
            for (int i = 0; i < aiNode.mNumChildren(); i++) {
                CachedNode childNode = new CachedNode();
                outNode.children.add(childNode);
                processNode(AINode.create(aiNode.mChildren().get(i)), aiScene, childNode, directory, flipUVs, id, joints);
            }
        }
    }

    private CachedMesh processMesh(AIMesh aiMesh, AIScene aiScene, String directory, boolean flipUVs, String id, Map<String, Joint> joints) {
        CachedMesh mesh = new CachedMesh();
        int vertexCount = aiMesh.mNumVertices();

        mesh.vertices = new float[vertexCount * 3];
        mesh.normals = new float[vertexCount * 3];
        mesh.uvs = new float[vertexCount * 2];

        AIVector3D.Buffer posBuffer = aiMesh.mVertices();
        AIVector3D.Buffer normBuffer = aiMesh.mNormals();
        AIVector3D.Buffer uvBuffer = aiMesh.mTextureCoords(0);

        for (int i = 0; i < vertexCount; i++) {
            AIVector3D pos = posBuffer.get(i);
            mesh.vertices[i * 3] = pos.x();
            mesh.vertices[i * 3 + 1] = pos.y();
            mesh.vertices[i * 3 + 2] = pos.z();

            if (normBuffer != null) {
                AIVector3D norm = normBuffer.get(i);
                mesh.normals[i * 3] = norm.x();
                mesh.normals[i * 3 + 1] = norm.y();
                mesh.normals[i * 3 + 2] = norm.z();
            }

            if (uvBuffer != null) {
                AIVector3D uv = uvBuffer.get(i);
                mesh.uvs[i * 2] = uv.x();
                mesh.uvs[i * 2 + 1] = flipUVs ? 1.0f - uv.y() : uv.y();
            }
        }

        AIFace.Buffer faceBuffer = aiMesh.mFaces();
        mesh.indices = new int[aiMesh.mNumFaces() * 3];
        int idx = 0;
        for (int i = 0; i < aiMesh.mNumFaces(); i++) {
            AIFace face = faceBuffer.get(i);
            IntBuffer faceIndices = face.mIndices();
            for (int j = 0; j < face.mNumIndices(); j++) {
                mesh.indices[idx++] = faceIndices.get(j);
            }
        }

        if (joints != null && aiMesh.mNumBones() > 0) {
            // so what we're tryna do here is take assimp's bone list and its weights and put them
            // in the vertex data, so from each vertex we can tell what bones affect it and by how much
            // asssimp just gives u a list of bones with each bone having a list of vertices it affects "and the weights" and we're trying
            // to inverse that
            mesh.boneIds = new int[vertexCount * ModelComponent.MAX_BONE_INFLUENCE];
            mesh.boneWeights = new float[vertexCount * ModelComponent.MAX_BONE_INFLUENCE];

            for (int b = 0; b < aiMesh.mNumBones(); b++) {
                AIBone aiBone = AIBone.create(aiMesh.mBones().get(b));
                Joint joint = joints.get(aiBone.mName().dataString());
                if (joint == null) continue; // shouldn't happen
                joint.inverseBindTransform = convert(aiBone.mOffsetMatrix());

                AIVertexWeight.Buffer weights = aiBone.mWeights();
                for (int w = 0; w < aiBone.mNumWeights(); w++) {
                    AIVertexWeight vw = weights.get(w);
                    int vId = vw.mVertexId();
                    float weight = vw.mWeight();
                    // find an untaken slot for the bone and its weight
                    for (int slot = 0; slot < ModelComponent.MAX_BONE_INFLUENCE; slot++) {
                        if (mesh.boneWeights[vId * ModelComponent.MAX_BONE_INFLUENCE + slot] == 0f) {
                            mesh.boneIds[vId * ModelComponent.MAX_BONE_INFLUENCE + slot] = joint.id;
                            mesh.boneWeights[vId * ModelComponent.MAX_BONE_INFLUENCE + slot] = weight;
                            break;
                        }
                    }
                }
            }

            // if a vertex was originally influenced by more than MAX_BONE_INFLUENCE then the total weights might not be a solid 1.0
            // so we js go through them, divide each weight by their sum so they can all add up to 1
            for (int v = 0; v < vertexCount; v++) {
                float sum = 0f;
                for (int slot = 0; slot < ModelComponent.MAX_BONE_INFLUENCE; slot++)
                    sum += mesh.boneWeights[v * ModelComponent.MAX_BONE_INFLUENCE + slot];
                if (sum > 0f) {
                    for (int slot = 0; slot < ModelComponent.MAX_BONE_INFLUENCE; slot++)
                        mesh.boneWeights[v * ModelComponent.MAX_BONE_INFLUENCE + slot] /= sum;
                }
            }
        }

        int matIndex = aiMesh.mMaterialIndex();
        if (matIndex >= 0 && aiScene.mMaterials() != null) {
            AIMaterial aiMaterial = AIMaterial.create(aiScene.mMaterials().get(matIndex));

            Material mat = mesh.material;

            mat.setTexture(MaterialTexture.ALBEDO, loadFirstTexture(aiMaterial, aiScene, directory, id, 0,
                    aiTextureType_BASE_COLOR, aiTextureType_DIFFUSE));

            int normalFlags = 0;
            if (importOptions.normalEncoding() == NormalMapEncoding.RG_RECONSTRUCT_Z) normalFlags |= TextureLoader.TEXTURE_RECONSTRUCT_Z;
            if (importOptions.invertNormalGreen()) normalFlags |= TextureLoader.TEXTURE_INVERT_GREEN;

            mat.setTexture(MaterialTexture.NORMAL, loadFirstTexture(aiMaterial, aiScene, directory, id, normalFlags,
                    aiTextureType_NORMALS, aiTextureType_HEIGHT)); // map_Bump fallback

            Texture rough = loadFirstTexture(aiMaterial, aiScene, directory, id, 0, aiTextureType_DIFFUSE_ROUGHNESS);
            Texture metal = loadFirstTexture(aiMaterial, aiScene, directory, id, 0, aiTextureType_METALNESS);

            switch (importOptions.specularMap()) {
                case PACKED_ORM, PACKED_ORM_NO_AO -> {
                    int ormFlags = importOptions.specularMap() == SpecularMapMode.PACKED_ORM_NO_AO ? TextureLoader.TEXTURE_FORCE_WHITE_R : 0;
                    Texture orm = loadFirstTexture(aiMaterial, aiScene, directory, id, ormFlags, aiTextureType_SPECULAR);
                    if (orm.getID() != -1) { rough = orm; metal = orm; } // same Texture in both slots -> isPacked == true
                }
                case METALNESS -> {
                    if (metal.getID() == -1) metal = loadFirstTexture(aiMaterial, aiScene, directory, id, 0, aiTextureType_SPECULAR);
                }
                case IGNORE -> {}
            }
            mat.setTexture(MaterialTexture.ROUGHNESS, rough);
            mat.setTexture(MaterialTexture.METALNESS, metal);

            mat.setTexture(MaterialTexture.AO, loadFirstTexture(aiMaterial, aiScene, directory, id, 0,
                    aiTextureType_AMBIENT_OCCLUSION, aiTextureType_LIGHTMAP, aiTextureType_AMBIENT));

            mat.setTexture(MaterialTexture.EMISSIVE, loadFirstTexture(aiMaterial, aiScene, directory, id, 0,
                    aiTextureType_EMISSIVE));

            mat.setTexture(MaterialTexture.OPACITY, loadFirstTexture(aiMaterial, aiScene, directory, id, 0,
                    aiTextureType_OPACITY));


            try (MemoryStack stack = MemoryStack.stackPush()) {
                AIColor4D color = AIColor4D.malloc(stack);
                if (aiGetMaterialColor(aiMaterial, AI_MATKEY_COLOR_DIFFUSE, aiTextureType_NONE, 0, color) == aiReturn_SUCCESS) {
                    mesh.material.albedo.set(color.r(), color.g(), color.b());
                }
                if (aiGetMaterialColor(aiMaterial, AI_MATKEY_COLOR_EMISSIVE, aiTextureType_NONE, 0, color) == aiReturn_SUCCESS) {
                    mesh.material.emissive.set(color.r(), color.g(), color.b());
                }

                FloatBuffer floatOut = stack.mallocFloat(1);
                IntBuffer maxOut = stack.mallocInt(1);
                maxOut.put(0, 1);

                if (aiGetMaterialFloatArray(aiMaterial, AI_MATKEY_EMISSIVE_INTENSITY, aiTextureType_NONE, 0, floatOut, maxOut) == aiReturn_SUCCESS) {
                    mesh.material.emissiveStrength = floatOut.get(0);
                }

                maxOut.put(0, 1);
                if (aiGetMaterialFloatArray(aiMaterial, AI_MATKEY_OPACITY, aiTextureType_NONE, 0, floatOut, maxOut) == aiReturn_SUCCESS) {
                    mesh.material.opacity = floatOut.get(0);
                }


                AIString alphaModeStr = AIString.calloc();
                if (aiGetMaterialString(aiMaterial, "$mat.gltf.alphaMode", aiTextureType_NONE, 0, alphaModeStr) == aiReturn_SUCCESS
                        && "MASK".equals(alphaModeStr.dataString())) {
                    mesh.material.alphaCutout = true;
                    maxOut.put(0, 1);
                    if (aiGetMaterialFloatArray(aiMaterial, "$mat.gltf.alphaCutoff", aiTextureType_NONE, 0, floatOut, maxOut) == aiReturn_SUCCESS) {
                        mesh.material.alphaMaskThreshold = floatOut.get(0);
                    }
                }

                alphaModeStr.free();
                if (mat.alphaCutout && mat.getOpacityTexture().getID() != -1) {
                    mat.setAlphaMaskTexture(mat.getOpacityTexture());
                    mesh.material.setOpacityTexture(Texture.emptyTexture());
                }
            }
        }

        return mesh;
    }

    private Texture loadFirstTexture(AIMaterial m, AIScene s, String dir, String id, int extraFlags, int... types) {
        for (int type : types) {
            Texture tex = loadMaterialTexture(m, type, s, dir, id, extraFlags);
            if (tex != null) return tex;
        }
        return Texture.emptyTexture();
    }

    private Texture loadMaterialTexture(AIMaterial material, int texType, AIScene aiScene, String directory, String modelid, int extraFlags) {
        if (aiGetMaterialTextureCount(material, texType) <= 0) return null;

        AIString aiPath = AIString.calloc();
        int result = aiGetMaterialTexture(material, texType, 0, aiPath, (IntBuffer) null, null, null, null, null, null);
        if (result != aiReturn_SUCCESS) {
            aiPath.free();
            return null;
        }

        String relativePath = aiPath.dataString();
        aiPath.free();
        int flags = TEXTURE_BLENDED | TEXTURE_REPEATED | TEXTURE_FLIPPED | extraFlags;

        if (relativePath.startsWith("*")) {
            int texIndex = Integer.parseInt(relativePath.substring(1));
            String key = modelid + "__embedded__" + texIndex + "|" + flags;

            Texture cached = assetService.textures.getTexture(key);
            if (cached != null) return cached;

            int[] w = new int[1], h = new int[1];
            ByteBuffer pixels = extractEmbeddedPixels(aiScene, texIndex, w, h);
            if (pixels == null) return null;

            Texture tex = engine.getThreadService().runMainThreadBlocking(
                    () -> assetService.textures.loadTexture(key, pixels, w[0], h[0], flags));
            stbi_image_free(pixels);
            return tex;
        }

        if (relativePath.toLowerCase().endsWith(".dds")) {
            relativePath = relativePath.substring(0, relativePath.length() - 4) + ".png";
        }

        String fullPath = (directory + relativePath).replace('\\', '/');
        return engine.getThreadService().runMainThreadBlocking(() -> assetService.textures.loadTexture(fullPath, flags));
    }

    private ByteBuffer extractEmbeddedPixels(AIScene aiScene, int index, int[] w, int[] h) {
        AITexture aiTex = AITexture.create(aiScene.mTextures().get(index));
        int[] ch = new int[1];
        stbi_set_flip_vertically_on_load(false);

        if (aiTex.mHeight() == 0) {
            return stbi_load_from_memory(aiTex.pcDataCompressed(), w, h, ch, 4);
        } else {
            w[0] = aiTex.mWidth();
            h[0] = aiTex.mHeight();
            AITexel.Buffer texels = aiTex.pcData();
            ByteBuffer data = BufferUtils.createByteBuffer(w[0] * h[0] * 4);
            for (int i = 0; i < w[0] * h[0]; i++) {
                AITexel t = texels.get(i);
                data.put(t.r()).put(t.g()).put(t.b()).put(t.a());
            }
            data.flip();
            return data;
        }
    }

    private List<Animation> extractAnimations(AIScene aiScene, Map<String, Joint> jointsByName, Joint skeleton) {
        List<Animation> animations = new ArrayList<>();
        if (aiScene.mAnimations() == null) return animations;

        for (int a = 0; a < aiScene.mNumAnimations(); a++) {
            AIAnimation aiAnim = AIAnimation.create(aiScene.mAnimations().get(a));
            double ticksPerSecond = aiAnim.mTicksPerSecond() != 0 ? aiAnim.mTicksPerSecond() : 25.0;

            TreeSet<Double> times = new TreeSet<>();
            for (int c = 0; c < aiAnim.mNumChannels(); c++) {
                AINodeAnim channel = AINodeAnim.create(aiAnim.mChannels().get(c));
                for (int k = 0; k < channel.mNumPositionKeys(); k++) times.add(channel.mPositionKeys().get(k).mTime());
                for (int k = 0; k < channel.mNumRotationKeys(); k++) times.add(channel.mRotationKeys().get(k).mTime());
            }

            List<Keyframe> keyframes = new ArrayList<>();
            for (double tick : times) {
                JointTransform[] transforms = new JointTransform[jointsByName.size()];
                for (Joint j : jointsByName.values()) transforms[j.id] = bindPoseTransform(j);

                for (int c = 0; c < aiAnim.mNumChannels(); c++) {
                    AINodeAnim channel = AINodeAnim.create(aiAnim.mChannels().get(c));
                    Joint joint = jointsByName.get(channel.mNodeName().dataString());
                    if (joint == null) continue;
                    transforms[joint.id] = sampleChannel(channel, tick);
                }
                keyframes.add(new Keyframe((float) (tick / ticksPerSecond), Arrays.asList(transforms)));
            }

            float duration = (float) (aiAnim.mDuration() / ticksPerSecond);
            animations.add(new Animation(aiAnim.mName().dataString(), duration, keyframes, skeleton));
        }
        return animations;
    }

    private JointTransform bindPoseTransform(Joint joint) {
        Vector3f pos = new Vector3f();
        Quaternionf rot = new Quaternionf();
        joint.localBindTransform.getTranslation(pos);
        joint.localBindTransform.getUnnormalizedRotation(rot);
        return new JointTransform(pos, rot);
    }

    private JointTransform sampleChannel(AINodeAnim channel, double tick) {
        return new JointTransform(samplePosition(channel, tick), sampleRotation(channel, tick));
    }

    private Vector3f samplePosition(AINodeAnim channel, double tick) {
        int count = channel.mNumPositionKeys();
        if (count == 0) return new Vector3f();
        AIVectorKey.Buffer keys = channel.mPositionKeys();
        if (count == 1 || tick <= keys.get(0).mTime()) return toVec3(keys.get(0).mValue());
        if (tick >= keys.get(count - 1).mTime()) return toVec3(keys.get(count - 1).mValue());

        for (int i = 0; i < count - 1; i++) {
            AIVectorKey a = keys.get(i), b = keys.get(i + 1);
            if (tick >= a.mTime() && tick <= b.mTime()) {
                float t = (float) ((tick - a.mTime()) / (b.mTime() - a.mTime()));
                return toVec3(a.mValue()).lerp(toVec3(b.mValue()), t);
            }
        }
        return toVec3(keys.get(count - 1).mValue());
    }

    private Quaternionf sampleRotation(AINodeAnim channel, double tick) {
        int count = channel.mNumRotationKeys();
        if (count == 0) return new Quaternionf();
        AIQuatKey.Buffer keys = channel.mRotationKeys();
        if (count == 1 || tick <= keys.get(0).mTime()) return toQuat(keys.get(0).mValue());
        if (tick >= keys.get(count - 1).mTime()) return toQuat(keys.get(count - 1).mValue());

        for (int i = 0; i < count - 1; i++) {
            AIQuatKey a = keys.get(i), b = keys.get(i + 1);
            if (tick >= a.mTime() && tick <= b.mTime()) {
                float t = (float) ((tick - a.mTime()) / (b.mTime() - a.mTime()));
                return toQuat(a.mValue()).slerp(toQuat(b.mValue()), t);
            }
        }
        return toQuat(keys.get(count - 1).mValue());
    }

    private Vector3f toVec3(AIVector3D v) { return new Vector3f(v.x(), v.y(), v.z()); }
    private Quaternionf toQuat(AIQuaternion q) { return new Quaternionf(q.x(), q.y(), q.z(), q.w()); }


}
