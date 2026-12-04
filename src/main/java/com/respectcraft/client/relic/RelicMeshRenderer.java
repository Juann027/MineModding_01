package com.respectcraft.client.relic;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import org.joml.Matrix3f;
import org.joml.Matrix4f;
import org.joml.Vector3f;
import org.joml.Vector4f;
import software.bernie.geckolib.cache.object.BakedGeoModel;
import software.bernie.geckolib.cache.object.GeoBone;
import software.bernie.geckolib.cache.object.GeoCube;
import software.bernie.geckolib.cache.object.GeoQuad;
import software.bernie.geckolib.cache.object.GeoVertex;
import software.bernie.geckolib.util.RenderUtil;

/**
 * Desenha um modelo GeckoLib ja carregado (cache do GeckoLib, recarregado com os recursos), sem animatable nem
 * controller: os estados animados das reliquias sao procedurais ({@link RelicRenderLayer}). Vetores de trabalho
 * reaproveitados (thread de render): nada e alocado por vertice ou por quadro.
 */
final class RelicMeshRenderer {
    private static final Vector3f NORMAL = new Vector3f();
    private static final Vector4f POS = new Vector4f();

    private RelicMeshRenderer() {}

    static void render(PoseStack stack, BakedGeoModel model, VertexConsumer buffer, int light, int overlay, int color) {
        for (GeoBone bone : model.topLevelBones()) renderBone(stack, bone, buffer, light, overlay, color);
    }

    private static void renderBone(PoseStack stack, GeoBone bone, VertexConsumer buffer, int light, int overlay, int color) {
        if (bone.isHidden()) return;
        stack.pushPose();
        RenderUtil.prepMatrixForBone(stack, bone);
        for (GeoCube cube : bone.getCubes()) {
            stack.pushPose();
            RenderUtil.translateToPivotPoint(stack, cube);
            RenderUtil.rotateMatrixAroundCube(stack, cube);
            RenderUtil.translateAwayFromPivotPoint(stack, cube);
            Matrix3f normalMatrix = stack.last().normal();
            Matrix4f pose = stack.last().pose();
            for (GeoQuad quad : cube.quads()) {
                if (quad == null) continue;
                normalMatrix.transform(NORMAL.set(quad.normal()));
                RenderUtil.fixInvertedFlatCube(cube, NORMAL);
                for (GeoVertex vertex : quad.vertices()) {
                    pose.transform(POS.set(vertex.position().x(), vertex.position().y(), vertex.position().z(), 1F));
                    buffer.addVertex(POS.x(), POS.y(), POS.z(), color, vertex.texU(), vertex.texV(), overlay, light,
                            NORMAL.x(), NORMAL.y(), NORMAL.z());
                }
            }
            stack.popPose();
        }
        if (!bone.isHidingChildren()) for (GeoBone child : bone.getChildBones()) renderBone(stack, child, buffer, light, overlay, color);
        stack.popPose();
    }
}
