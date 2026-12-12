package com.dark.proceduralspider.ik;

import com.dark.proceduralspider.math.MathUtil;
import org.bukkit.util.Vector;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

/**
 * Constrained 3D Damped Least Squares (Levenberg-Marquardt) Inverse Kinematics solver:
 * solves (J^T * J + lambda^2 * I) * step = -J^T * error with active-set cone/hinge joint clamping
 * and adaptive damping + backtracking line search for smooth, singularity-free spider legs.
 */
public final class DampedLeastSquaresSolver {
    private static final double EPSILON = 1e-6;

    private enum JointParam { ANGLE, SWING_X, SWING_Y, TWIST }

    private record ParamDesc(int jointIndex, JointParam param) {
    }

    private record EvalMetrics(double[] errorVector, double score, boolean solved) {
    }

    public record Options(
            int iterations,
            double tolerance,
            double damping,
            double minDamping,
            double maxDamping,
            double dampingScale,
            double finiteDifference,
            double maxStep,
            double minStepScale
    ) {
        public static Options defaults() {
            return new Options(24, 0.01, 0.1, 0.02, 8.0, 2.5, 0.3, 1.0, 1.0 / 64.0);
        }
    }

    private final Options options;

    public DampedLeastSquaresSolver(Options options) {
        this.options = options;
    }

    public void solve(IKChain3D chain, IKChain3D.IKChainPose3D pose, IKChain3D.IKTarget3D target) {
        List<ParamDesc> params = listParameters(pose);
        if (params.isEmpty()) return;

        EvalMetrics current = evaluate(chain, pose, target);
        IKChain3D.IKChainPose3D bestPose = pose.copyPose();
        EvalMetrics best = current;
        double damping = MathUtil.clamp(options.damping(), options.minDamping(), options.maxDamping());

        for (int iter = 0; iter < options.iterations(); iter++) {
            if (current.solved()) break;

            double[][] jacobian = computeJacobian(chain, pose, target, current, params, options.finiteDifference());
            double[] step = solveConstrainedStep(chain, pose, params, jacobian, current.errorVector(), damping);
            if (step == null) {
                damping = Math.min(options.maxDamping(), damping * options.dampingScale());
                continue;
            }

            limitStepMagnitude(step, options.maxStep());

            boolean accepted = false;
            double scale = 1.0;
            while (scale >= options.minStepScale()) {
                IKChain3D.IKChainPose3D trial = pose.copyPose();
                applyStep(chain, trial, params, step, scale);
                EvalMetrics trialMetrics = evaluate(chain, trial, target);
                if (trialMetrics.score() < current.score() - EPSILON) {
                    pose.copyFrom(trial);
                    current = trialMetrics;
                    accepted = true;
                    if (trialMetrics.score() < best.score() - EPSILON) {
                        bestPose = trial.copyPose();
                        best = trialMetrics;
                    }
                    damping = Math.max(options.minDamping(), damping / options.dampingScale());
                    break;
                }
                scale *= 0.5;
            }

            if (!accepted) {
                damping = Math.min(options.maxDamping(), damping * options.dampingScale());
            }
        }

        pose.copyFrom(bestPose);
    }

    private EvalMetrics evaluate(IKChain3D chain, IKChain3D.IKChainPose3D pose, IKChain3D.IKTarget3D target) {
        List<IKChain3D.IKChainWorldNode3D> nodes = chain.getWorldNodes(pose);
        Vector tip = nodes.get(nodes.size() - 1).position();
        double ex = target.position.getX() - tip.getX();
        double ey = target.position.getY() - tip.getY();
        double ez = target.position.getZ() - tip.getZ();
        double score = ex * ex + ey * ey + ez * ez;
        boolean solved = Math.sqrt(score) <= options.tolerance();
        return new EvalMetrics(new double[]{ex, ey, ez}, score, solved);
    }

    private static List<ParamDesc> listParameters(IKChain3D.IKChainPose3D pose) {
        List<ParamDesc> out = new ArrayList<>();
        for (int i = 0; i < pose.segments.size(); i++) {
            IKChain3D.IKJointPose3D state = pose.segments.get(i);
            if (state instanceof IKChain3D.IKHingeJointState3D) {
                out.add(new ParamDesc(i, JointParam.ANGLE));
            } else if (state instanceof IKChain3D.IKSwingTwistJointState3D) {
                out.add(new ParamDesc(i, JointParam.SWING_X));
                out.add(new ParamDesc(i, JointParam.SWING_Y));
                out.add(new ParamDesc(i, JointParam.TWIST));
            }
        }
        return out;
    }

    private double[][] computeJacobian(
            IKChain3D chain,
            IKChain3D.IKChainPose3D pose,
            IKChain3D.IKTarget3D target,
            EvalMetrics base,
            List<ParamDesc> params,
            double h
    ) {
        int rows = base.errorVector().length;
        int cols = params.size();
        double[][] j = new double[rows][cols];

        for (int col = 0; col < cols; col++) {
            ParamDesc p = params.get(col);
            IKChain3D.IKChainPose3D fwd = pose.copyPose();
            IKChain3D.IKChainPose3D bwd = pose.copyPose();
            double fwdDelta = perturb(chain, fwd, p, h);
            double bwdDelta = perturb(chain, bwd, p, -h);

            if (Math.abs(fwdDelta) > EPSILON && Math.abs(bwdDelta) > EPSILON) {
                double[] fm = evaluate(chain, fwd, target).errorVector();
                double[] bm = evaluate(chain, bwd, target).errorVector();
                double denom = fwdDelta - bwdDelta;
                for (int r = 0; r < rows; r++) {
                    j[r][col] = (fm[r] - bm[r]) / denom;
                }
                continue;
            }

            double[] sampled = null;
            double denom = 0.0;
            if (Math.abs(fwdDelta) > EPSILON) {
                sampled = evaluate(chain, fwd, target).errorVector();
                denom = fwdDelta;
            } else if (Math.abs(bwdDelta) > EPSILON) {
                sampled = evaluate(chain, bwd, target).errorVector();
                denom = bwdDelta;
            }
            if (sampled != null && Math.abs(denom) > EPSILON) {
                for (int r = 0; r < rows; r++) {
                    j[r][col] = (sampled[r] - base.errorVector()[r]) / denom;
                }
            }
        }
        return j;
    }

    private static double[] solveConstrainedStep(
            IKChain3D chain,
            IKChain3D.IKChainPose3D pose,
            List<ParamDesc> params,
            double[][] jacobian,
            double[] errorVector,
            double damping
    ) {
        int cols = params.size();
        boolean[] active = new boolean[cols];
        Arrays.fill(active, true);

        while (true) {
            double[] step = solveRestricted(jacobian, errorVector, damping, active);
            if (step == null) return null;

            boolean pinned = false;
            boolean anyActive = false;
            for (int i = 0; i < cols; i++) {
                if (!active[i]) continue;
                double delta = step[i];
                if (Math.abs(delta) <= EPSILON) {
                    anyActive = true;
                    continue;
                }
                double clamped = clampDelta(chain, pose, params.get(i), delta);
                step[i] = clamped;
                if (Math.abs(clamped) <= EPSILON) {
                    active[i] = false;
                    pinned = true;
                } else {
                    anyActive = true;
                }
            }
            if (!pinned) return step;
            if (!anyActive) return null;
        }
    }

    private static double[] solveRestricted(double[][] jacobian, double[] errorVector, double damping, boolean[] active) {
        int[] map = new int[active.length];
        int size = 0;
        for (int i = 0; i < active.length; i++) {
            if (active[i]) map[size++] = i;
        }
        if (size == 0) return null;

        double[][] normal = new double[size][size];
        double[] rhs = new double[size];
        double lam2 = damping * damping;

        for (int r = 0; r < jacobian.length; r++) {
            double err = errorVector[r];
            for (int c = 0; c < size; c++) {
                double left = jacobian[r][map[c]];
                rhs[c] -= left * err;
                for (int inner = 0; inner < size; inner++) {
                    normal[c][inner] += left * jacobian[r][map[inner]];
                }
            }
        }
        for (int i = 0; i < size; i++) {
            normal[i][i] += lam2;
        }

        double[] sol = solveLinearSystem(normal, rhs);
        if (sol == null) return null;

        double[] full = new double[active.length];
        for (int i = 0; i < size; i++) {
            if (!Double.isFinite(sol[i])) return null;
            full[map[i]] = sol[i];
        }
        return full;
    }

    private static double[] solveLinearSystem(double[][] matrix, double[] rhs) {
        int n = rhs.length;
        double[][] aug = new double[n][n + 1];
        for (int r = 0; r < n; r++) {
            System.arraycopy(matrix[r], 0, aug[r], 0, n);
            aug[r][n] = rhs[r];
        }

        for (int pivot = 0; pivot < n; pivot++) {
            int pivotRow = pivot;
            for (int r = pivot + 1; r < n; r++) {
                if (Math.abs(aug[r][pivot]) > Math.abs(aug[pivotRow][pivot])) {
                    pivotRow = r;
                }
            }
            if (Math.abs(aug[pivotRow][pivot]) <= EPSILON) return null;

            if (pivotRow != pivot) {
                double[] tmp = aug[pivot];
                aug[pivot] = aug[pivotRow];
                aug[pivotRow] = tmp;
            }

            double[] pRow = aug[pivot];
            double pVal = pRow[pivot];
            for (int c = pivot; c <= n; c++) {
                pRow[c] /= pVal;
            }

            for (int r = 0; r < n; r++) {
                if (r == pivot) continue;
                double[] row = aug[r];
                double factor = row[pivot];
                if (Math.abs(factor) <= EPSILON) continue;
                for (int c = pivot; c <= n; c++) {
                    row[c] -= factor * pRow[c];
                }
            }
        }

        double[] result = new double[n];
        for (int i = 0; i < n; i++) {
            result[i] = aug[i][n];
        }
        return result;
    }

    private static double perturb(IKChain3D chain, IKChain3D.IKChainPose3D pose, ParamDesc p, double delta) {
        double applied = clampDelta(chain, pose, p, delta);
        applyDelta(chain, pose, p, applied);
        return applied;
    }

    private static double clampDelta(IKChain3D chain, IKChain3D.IKChainPose3D pose, ParamDesc p, double delta) {
        IKChain3D.IKJoint3D joint = chain.segments().get(p.jointIndex()).joint();
        IKChain3D.IKJointPose3D state = pose.segments.get(p.jointIndex());

        if (joint instanceof IKChain3D.IKHingeJoint3D hinge && state instanceof IKChain3D.IKHingeJointState3D hs) {
            return MathUtil.clamp(hs.angle + delta, hinge.minAngle(), hinge.maxAngle()) - hs.angle;
        }
        if (joint instanceof IKChain3D.IKSwingTwistJoint3D st && state instanceof IKChain3D.IKSwingTwistJointState3D sts) {
            return switch (p.param()) {
                case SWING_X -> {
                    double lim = IKChain3D.swingComponentLimit(sts.swingY, st.maxSwing());
                    yield MathUtil.clamp(sts.swingX + delta, -lim, lim) - sts.swingX;
                }
                case SWING_Y -> {
                    double lim = IKChain3D.swingComponentLimit(sts.swingX, st.maxSwing());
                    yield MathUtil.clamp(sts.swingY + delta, -lim, lim) - sts.swingY;
                }
                case TWIST -> MathUtil.clamp(sts.twist + delta, st.minTwist(), st.maxTwist()) - sts.twist;
                case ANGLE -> 0.0;
            };
        }
        throw new IllegalStateException("Mismatched joint topology");
    }

    private static void applyDelta(IKChain3D chain, IKChain3D.IKChainPose3D pose, ParamDesc p, double delta) {
        IKChain3D.IKJointPose3D state = pose.segments.get(p.jointIndex());
        if (state instanceof IKChain3D.IKHingeJointState3D hs) {
            hs.angle += delta;
        } else if (state instanceof IKChain3D.IKSwingTwistJointState3D sts) {
            switch (p.param()) {
                case SWING_X -> sts.swingX += delta;
                case SWING_Y -> sts.swingY += delta;
                case TWIST -> sts.twist += delta;
                case ANGLE -> {}
            }
        }
    }

    private static void applyStep(IKChain3D chain, IKChain3D.IKChainPose3D pose, List<ParamDesc> params, double[] step, double scale) {
        for (int i = 0; i < params.size(); i++) {
            ParamDesc p = params.get(i);
            applyDelta(chain, pose, p, clampDelta(chain, pose, p, step[i] * scale));
        }
    }

    private static void limitStepMagnitude(double[] step, double maxStep) {
        double maxMag = 0.0;
        for (double v : step) maxMag = Math.max(maxMag, Math.abs(v));
        if (maxMag <= maxStep || maxMag <= EPSILON) return;
        double s = maxStep / maxMag;
        for (int i = 0; i < step.length; i++) step[i] *= s;
    }
}
