package com.dark.proceduralspider.ik;

import com.dark.proceduralspider.math.MathUtil;
import org.bukkit.util.Vector;
import org.joml.Quaternionf;

import java.util.ArrayList;
import java.util.List;

/**
 * 3D Kinematic Chain with constrained Hinge and Swing-Twist Cone joints.
 * Forward kinematics advances along local +Z (CHAIN_AXIS) for each segment length.
 */
public final class IKChain3D {
    public static final double REST_BIAS = 0.035;
    private static final double SWING_EPSILON = 1e-9;

    public sealed interface IKJoint3D permits IKHingeJoint3D, IKSwingTwistJoint3D {
        Quaternionf rotation(IKJointPose3D state);
        IKJointPose3D restState();
    }

    public sealed interface IKJointPose3D permits IKHingeJointState3D, IKSwingTwistJointState3D {
        IKJointPose3D copyPose();
        void copyFrom(IKJointPose3D other);
    }

    public record IKHingeJoint3D(double minAngle, double maxAngle, Vector axis, Vector reference) implements IKJoint3D {
        public IKHingeJoint3D {
            if (minAngle > maxAngle) throw new IllegalArgumentException("minAngle > maxAngle");
            if (axis.lengthSquared() <= 0.0) throw new IllegalArgumentException("axis zero");
            if (reference.lengthSquared() <= 0.0) throw new IllegalArgumentException("reference zero");
            axis = axis.clone();
            reference = reference.clone();
        }

        @Override
        public Quaternionf rotation(IKJointPose3D state) {
            if (!(state instanceof IKHingeJointState3D hinge)) {
                throw new IllegalArgumentException("Expected IKHingeJointState3D");
            }
            return new Quaternionf().fromAxisAngleRad(axis.toVector3f(), (float) hinge.angle);
        }

        @Override
        public IKJointPose3D restState() {
            double init;
            if (minAngle >= 0.0) init = minAngle + REST_BIAS;
            else if (maxAngle <= 0.0) init = maxAngle - REST_BIAS;
            else init = REST_BIAS;
            return new IKHingeJointState3D(MathUtil.clamp(init, minAngle, maxAngle));
        }
    }

    public record IKSwingTwistJoint3D(double maxSwing, double minTwist, double maxTwist, Vector referenceAxis) implements IKJoint3D {
        public IKSwingTwistJoint3D {
            if (maxSwing < 0.0) throw new IllegalArgumentException("maxSwing < 0");
            if (minTwist > maxTwist) throw new IllegalArgumentException("minTwist > maxTwist");
            if (referenceAxis.lengthSquared() <= 0.0) throw new IllegalArgumentException("referenceAxis zero");
            referenceAxis = referenceAxis.clone();
        }

        @Override
        public Quaternionf rotation(IKJointPose3D state) {
            if (!(state instanceof IKSwingTwistJointState3D st)) {
                throw new IllegalArgumentException("Expected IKSwingTwistJointState3D");
            }
            Quaternionf swing = swingRotation(st.swingX, st.swingY);
            Quaternionf twist = new Quaternionf().fromAxisAngleRad(0f, 0f, 1f, (float) st.twist);
            return swing.mul(twist).normalize();
        }

        @Override
        public IKJointPose3D restState() {
            return new IKSwingTwistJointState3D(0.0, 0.0, 0.0);
        }
    }

    public static final class IKHingeJointState3D implements IKJointPose3D {
        public double angle;

        public IKHingeJointState3D(double angle) {
            this.angle = angle;
        }

        @Override
        public IKJointPose3D copyPose() {
            return new IKHingeJointState3D(angle);
        }

        @Override
        public void copyFrom(IKJointPose3D other) {
            if (!(other instanceof IKHingeJointState3D src)) {
                throw new IllegalArgumentException("Mismatched joint state");
            }
            this.angle = src.angle;
        }
    }

    public static final class IKSwingTwistJointState3D implements IKJointPose3D {
        public double swingX;
        public double swingY;
        public double twist;

        public IKSwingTwistJointState3D(double swingX, double swingY, double twist) {
            this.swingX = swingX;
            this.swingY = swingY;
            this.twist = twist;
        }

        @Override
        public IKJointPose3D copyPose() {
            return new IKSwingTwistJointState3D(swingX, swingY, twist);
        }

        @Override
        public void copyFrom(IKJointPose3D other) {
            if (!(other instanceof IKSwingTwistJointState3D src)) {
                throw new IllegalArgumentException("Mismatched joint state");
            }
            this.swingX = src.swingX;
            this.swingY = src.swingY;
            this.twist = src.twist;
        }
    }

    public record IKChainSegment3D(double length, IKJoint3D joint) {
    }

    public record IKChainWorldNode3D(Vector position, Quaternionf worldRotation, Quaternionf localRotation) {
    }

    public static final class IKTarget3D {
        public final Vector position;
        public Quaternionf orientation;

        public IKTarget3D(Vector position, Quaternionf orientation) {
            this.position = position.clone();
            this.orientation = orientation == null ? null : new Quaternionf(orientation);
        }
    }

    public static final class IKChainPose3D {
        public final Vector position;
        public final Quaternionf orientation;
        public final List<IKJointPose3D> segments;

        public IKChainPose3D(Vector position, Quaternionf orientation, List<IKJointPose3D> segments) {
            this.position = position;
            this.orientation = orientation;
            this.segments = segments;
        }

        public IKChainPose3D copyPose() {
            List<IKJointPose3D> copy = new ArrayList<>(segments.size());
            for (IKJointPose3D seg : segments) {
                copy.add(seg.copyPose());
            }
            return new IKChainPose3D(position.clone(), new Quaternionf(orientation), copy);
        }

        public void copyFrom(IKChainPose3D other) {
            position.copy(other.position);
            orientation.set(other.orientation);
            for (int i = 0; i < segments.size(); i++) {
                segments.get(i).copyFrom(other.segments.get(i));
            }
        }
    }

    private final List<IKChainSegment3D> segments;

    public IKChain3D(List<IKChainSegment3D> segments) {
        this.segments = List.copyOf(segments);
    }

    public List<IKChainSegment3D> segments() {
        return segments;
    }

    public double totalLength() {
        double sum = 0.0;
        for (IKChainSegment3D seg : segments) sum += seg.length();
        return sum;
    }

    public IKChainPose3D createPose(Vector position, Quaternionf orientation) {
        List<IKJointPose3D> states = new ArrayList<>(segments.size());
        for (IKChainSegment3D seg : segments) {
            states.add(seg.joint().restState());
        }
        return new IKChainPose3D(position.clone(), new Quaternionf(orientation), states);
    }

    public List<IKChainWorldNode3D> getWorldNodes(IKChainPose3D pose) {
        List<IKChainWorldNode3D> nodes = new ArrayList<>(segments.size() + 1);
        nodes.add(new IKChainWorldNode3D(pose.position.clone(), new Quaternionf(pose.orientation), new Quaternionf(pose.orientation)));

        Vector cursor = pose.position.clone();
        Quaternionf cursorRot = new Quaternionf(pose.orientation);
        for (int i = 0; i < segments.size(); i++) {
            IKChainSegment3D seg = segments.get(i);
            IKJointPose3D state = pose.segments.get(i);
            Quaternionf localRot = seg.joint().rotation(state).normalize();
            cursorRot.mul(localRot);
            cursor.add(MathUtil.rotate(MathUtil.forwardVector(), cursorRot).multiply(seg.length()));
            nodes.add(new IKChainWorldNode3D(cursor.clone(), new Quaternionf(cursorRot), localRot));
        }
        return nodes;
    }

    public static Quaternionf swingRotation(double x, double y) {
        double angle = Math.hypot(x, y);
        if (angle <= SWING_EPSILON) return new Quaternionf();
        return new Quaternionf().rotationAxis((float) angle, (float) (x / angle), (float) (y / angle), 0f);
    }

    public static double swingComponentLimit(double other, double maxSwing) {
        return Math.sqrt(Math.max(maxSwing * maxSwing - other * other, 0.0));
    }
}
