package com.dark.proceduralspider.spider;

import com.dark.proceduralspider.ik.DampedLeastSquaresSolver;
import com.dark.proceduralspider.ik.IKChain3D;
import com.dark.proceduralspider.math.MathUtil;
import org.bukkit.util.Vector;
import org.joml.Quaternionf;

import java.util.ArrayList;
import java.util.List;

/**
 * Per-leg 3D Inverse Kinematics wrapper solving hip/knee angles from spider torso to foot end-effector.
 */
public final class SpiderLegIK {
    private final SpiderOptions.LegPlan plan;
    private final IKChain3D chain;
    private final IKChain3D.IKChainPose3D pose;
    private final DampedLeastSquaresSolver solver;
    private final IKChain3D.IKTarget3D target;
    private List<IKChain3D.IKChainWorldNode3D> nodes = List.of();

    public SpiderLegIK(SpiderOptions.LegPlan plan) {
        this.plan = plan;
        List<IKChain3D.IKChainSegment3D> segs = new ArrayList<>(plan.segments.size());
        for (SpiderOptions.SegmentPlan sp : plan.segments) {
            segs.add(new IKChain3D.IKChainSegment3D(sp.length, sp.joint));
        }
        this.chain = new IKChain3D(segs);
        this.pose = chain.createPose(new Vector(0.0, 0.0, 0.0), new Quaternionf(plan.restOrientation));
        this.solver = new DampedLeastSquaresSolver(DampedLeastSquaresSolver.Options.defaults());
        this.target = new IKChain3D.IKTarget3D(new Vector(0.0, 0.0, 0.0), null);
    }

    public double totalLength() {
        return chain.totalLength();
    }

    public Vector attachmentPosition(Vector spiderPos, Quaternionf spiderOrient) {
        return MathUtil.rotate(plan.attachmentPosition, spiderOrient).add(spiderPos);
    }

    public void solve(Vector spiderPos, Quaternionf spiderOrient, Vector endEffector) {
        pose.position.copy(attachmentPosition(spiderPos, spiderOrient));
        pose.orientation.set(spiderOrient).mul(plan.restOrientation);
        target.position.copy(endEffector);

        solver.solve(chain, pose, target);
        nodes = chain.getWorldNodes(pose);
    }

    public List<IKChain3D.IKChainWorldNode3D> nodes() {
        return nodes;
    }

    public List<Vector> segmentTipPositions() {
        if (nodes.size() <= 1) return List.of();
        List<Vector> tips = new ArrayList<>(nodes.size() - 1);
        for (int i = 1; i < nodes.size(); i++) {
            tips.add(nodes.get(i).position());
        }
        return tips;
    }

    public List<Quaternionf> segmentModelRotations() {
        if (nodes.size() <= 1) return List.of();
        List<Quaternionf> rots = new ArrayList<>(nodes.size() - 1);
        for (int i = 1; i < nodes.size(); i++) {
            rots.add(new Quaternionf(nodes.get(i).worldRotation()));
        }
        return rots;
    }
}
