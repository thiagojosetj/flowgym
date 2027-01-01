package io.github.thiagojosetj.gym.ui.library.motion;

import androidx.annotation.ArrayRes;
import androidx.annotation.Nullable;

import io.github.thiagojosetj.gym.R;

/** Explicit catalog links allow resource shrinking without dynamic resource names. */
record Movement(@ArrayRes int labels, Pose pose) {
    interface Pose {
        void draw(Diagram frame, boolean second);
    }

    boolean viewedFromAbove() {
        return labels == R.array.motion_close_grip_bench_press
                || labels == R.array.motion_dumbbell_fly || labels == R.array.motion_incline_dumbbell_fly;
    }

    @Nullable
    static Movement lookup(@Nullable String code) {
        if (code == null) return null;
        return switch (code) {
            case "barbell_bench_press" -> new Movement(R.array.motion_barbell_bench_press,
                    ChestPoses::barbellBenchPress);
            case "incline_barbell_bench_press" -> new Movement(R.array.motion_incline_barbell_bench_press,
                    ChestPoses::inclineBarbellBenchPress);
            case "decline_barbell_bench_press" -> new Movement(R.array.motion_decline_barbell_bench_press,
                    ChestPoses::declineBarbellBenchPress);
            case "dumbbell_bench_press" -> new Movement(R.array.motion_dumbbell_bench_press,
                    ChestPoses::dumbbellBenchPress);
            case "incline_dumbbell_press" -> new Movement(R.array.motion_incline_dumbbell_press,
                    ChestPoses::inclineDumbbellPress);
            case "dumbbell_fly" -> new Movement(R.array.motion_dumbbell_fly,
                    ChestPoses::dumbbellFly);
            case "cable_crossover" -> new Movement(R.array.motion_cable_crossover,
                    ChestPoses::cableCrossover);
            case "machine_chest_press" -> new Movement(R.array.motion_machine_chest_press,
                    ChestPoses::machineChestPress);
            case "pec_deck" -> new Movement(R.array.motion_pec_deck,
                    ChestPoses::pecDeck);
            case "push_up" -> new Movement(R.array.motion_push_up,
                    ChestPoses::pushUp);
            case "chest_dip" -> new Movement(R.array.motion_chest_dip,
                    ChestPoses::chestDip);
            case "pull_up" -> new Movement(R.array.motion_pull_up,
                    BackPoses::pullUp);
            case "chin_up" -> new Movement(R.array.motion_chin_up,
                    BackPoses::chinUp);
            case "lat_pulldown" -> new Movement(R.array.motion_lat_pulldown,
                    BackPoses::latPulldown);
            case "seated_cable_row" -> new Movement(R.array.motion_seated_cable_row,
                    BackPoses::seatedCableRow);
            case "barbell_row" -> new Movement(R.array.motion_barbell_row,
                    BackPoses::barbellRow);
            case "one_arm_dumbbell_row" -> new Movement(R.array.motion_one_arm_dumbbell_row,
                    BackPoses::oneArmDumbbellRow);
            case "t_bar_row" -> new Movement(R.array.motion_t_bar_row,
                    BackPoses::tBarRow);
            case "straight_arm_pulldown" -> new Movement(R.array.motion_straight_arm_pulldown,
                    BackPoses::straightArmPulldown);
            case "barbell_shrug" -> new Movement(R.array.motion_barbell_shrug,
                    BackPoses::barbellShrug);
            case "face_pull" -> new Movement(R.array.motion_face_pull,
                    BackPoses::facePull);
            case "overhead_press" -> new Movement(R.array.motion_overhead_press,
                    ShoulderPoses::overheadPress);
            case "dumbbell_shoulder_press" -> new Movement(R.array.motion_dumbbell_shoulder_press,
                    ShoulderPoses::dumbbellShoulderPress);
            case "lateral_raise" -> new Movement(R.array.motion_lateral_raise,
                    ShoulderPoses::lateralRaise);
            case "cable_lateral_raise" -> new Movement(R.array.motion_cable_lateral_raise,
                    ShoulderPoses::cableLateralRaise);
            case "rear_delt_machine_fly" -> new Movement(R.array.motion_rear_delt_machine_fly,
                    ShoulderPoses::rearDeltMachineFly);
            case "front_raise" -> new Movement(R.array.motion_front_raise,
                    ShoulderPoses::frontRaise);
            case "barbell_curl" -> new Movement(R.array.motion_barbell_curl,
                    ArmPoses::barbellCurl);
            case "dumbbell_curl" -> new Movement(R.array.motion_dumbbell_curl,
                    ArmPoses::dumbbellCurl);
            case "hammer_curl" -> new Movement(R.array.motion_hammer_curl,
                    ArmPoses::hammerCurl);
            case "preacher_curl" -> new Movement(R.array.motion_preacher_curl,
                    ArmPoses::preacherCurl);
            case "triceps_pushdown" -> new Movement(R.array.motion_triceps_pushdown,
                    ArmPoses::tricepsPushdown);
            case "overhead_triceps_extension" -> new Movement(R.array.motion_overhead_triceps_extension,
                    ArmPoses::overheadTricepsExtension);
            case "skull_crusher" -> new Movement(R.array.motion_skull_crusher,
                    ArmPoses::skullCrusher);
            case "bench_dip" -> new Movement(R.array.motion_bench_dip,
                    ArmPoses::benchDip);
            case "wrist_curl" -> new Movement(R.array.motion_wrist_curl,
                    ArmPoses::wristCurl);
            case "back_squat" -> new Movement(R.array.motion_back_squat,
                    LowerPoses::backSquat);
            case "leg_press" -> new Movement(R.array.motion_leg_press,
                    LowerPoses::legPress);
            case "leg_extension" -> new Movement(R.array.motion_leg_extension,
                    LowerPoses::legExtension);
            case "lying_leg_curl" -> new Movement(R.array.motion_lying_leg_curl,
                    LowerPoses::lyingLegCurl);
            case "seated_leg_curl" -> new Movement(R.array.motion_seated_leg_curl,
                    LowerPoses::seatedLegCurl);
            case "romanian_deadlift" -> new Movement(R.array.motion_romanian_deadlift,
                    LowerPoses::romanianDeadlift);
            case "deadlift" -> new Movement(R.array.motion_deadlift,
                    LowerPoses::deadlift);
            case "hip_thrust" -> new Movement(R.array.motion_hip_thrust,
                    LowerPoses::hipThrust);
            case "bulgarian_split_squat" -> new Movement(R.array.motion_bulgarian_split_squat,
                    LowerPoses::bulgarianSplitSquat);
            case "walking_lunge" -> new Movement(R.array.motion_walking_lunge,
                    LowerPoses::walkingLunge);
            case "hip_adduction_machine" -> new Movement(R.array.motion_hip_adduction_machine,
                    LowerPoses::hipAdductionMachine);
            case "hip_abduction_machine" -> new Movement(R.array.motion_hip_abduction_machine,
                    LowerPoses::hipAbductionMachine);
            case "standing_calf_raise" -> new Movement(R.array.motion_standing_calf_raise,
                    LowerPoses::standingCalfRaise);
            case "seated_calf_raise" -> new Movement(R.array.motion_seated_calf_raise,
                    LowerPoses::seatedCalfRaise);
            case "plank" -> new Movement(R.array.motion_plank,
                    CorePoses::plank);
            case "crunch" -> new Movement(R.array.motion_crunch,
                    CorePoses::crunch);
            case "hanging_leg_raise" -> new Movement(R.array.motion_hanging_leg_raise,
                    CorePoses::hangingLegRaise);
            case "cable_crunch" -> new Movement(R.array.motion_cable_crunch,
                    CorePoses::cableCrunch);
            case "back_extension" -> new Movement(R.array.motion_back_extension,
                    CorePoses::backExtension);
            case "incline_dumbbell_fly" -> new Movement(R.array.motion_incline_dumbbell_fly,
                    ChestPoses::inclineDumbbellFly);
            case "chest_supported_dumbbell_row" -> new Movement(R.array.motion_chest_supported_dumbbell_row,
                    BackPoses::chestSupportedDumbbellRow);
            case "close_grip_lat_pulldown" -> new Movement(R.array.motion_close_grip_lat_pulldown,
                    BackPoses::closeGripLatPulldown);
            case "arnold_press" -> new Movement(R.array.motion_arnold_press,
                    ShoulderPoses::arnoldPress);
            case "cable_external_rotation" -> new Movement(R.array.motion_cable_external_rotation,
                    ShoulderPoses::cableExternalRotation);
            case "incline_dumbbell_curl" -> new Movement(R.array.motion_incline_dumbbell_curl,
                    ArmPoses::inclineDumbbellCurl);
            case "cable_biceps_curl" -> new Movement(R.array.motion_cable_biceps_curl,
                    ArmPoses::cableBicepsCurl);
            case "cable_overhead_triceps_extension" -> new Movement(R.array.motion_cable_overhead_triceps_extension,
                    ArmPoses::cableOverheadTricepsExtension);
            case "close_grip_bench_press" -> new Movement(R.array.motion_close_grip_bench_press,
                    ChestPoses::closeGripBenchPress);
            case "reverse_wrist_curl" -> new Movement(R.array.motion_reverse_wrist_curl,
                    ArmPoses::reverseWristCurl);
            case "reverse_barbell_curl" -> new Movement(R.array.motion_reverse_barbell_curl,
                    ArmPoses::reverseBarbellCurl);
            case "front_squat" -> new Movement(R.array.motion_front_squat,
                    LowerPoses::frontSquat);
            case "hack_squat" -> new Movement(R.array.motion_hack_squat,
                    LowerPoses::hackSquat);
            case "goblet_squat" -> new Movement(R.array.motion_goblet_squat,
                    LowerPoses::gobletSquat);
            case "dumbbell_romanian_deadlift" -> new Movement(R.array.motion_dumbbell_romanian_deadlift,
                    LowerPoses::dumbbellRomanianDeadlift);
            case "nordic_hamstring_curl" -> new Movement(R.array.motion_nordic_hamstring_curl,
                    LowerPoses::nordicHamstringCurl);
            case "cable_glute_kickback" -> new Movement(R.array.motion_cable_glute_kickback,
                    LowerPoses::cableGluteKickback);
            case "sumo_deadlift" -> new Movement(R.array.motion_sumo_deadlift,
                    LowerPoses::sumoDeadlift);
            case "cable_hip_adduction" -> new Movement(R.array.motion_cable_hip_adduction,
                    LowerPoses::cableHipAdduction);
            case "sumo_dumbbell_squat" -> new Movement(R.array.motion_sumo_dumbbell_squat,
                    LowerPoses::sumoDumbbellSquat);
            case "leg_press_calf_raise" -> new Movement(R.array.motion_leg_press_calf_raise,
                    LowerPoses::legPressCalfRaise);
            case "single_leg_calf_raise" -> new Movement(R.array.motion_single_leg_calf_raise,
                    LowerPoses::singleLegCalfRaise);
            case "ab_wheel_rollout" -> new Movement(R.array.motion_ab_wheel_rollout,
                    CorePoses::rollout);
            case "cable_woodchopper" -> new Movement(R.array.motion_cable_woodchopper,
                    CorePoses::woodchopper);
            case "good_morning" -> new Movement(R.array.motion_good_morning,
                    CorePoses::goodMorning);
            case "superman_hold" -> new Movement(R.array.motion_superman_hold,
                    CorePoses::superman);
            default -> null;
        };
    }
}
