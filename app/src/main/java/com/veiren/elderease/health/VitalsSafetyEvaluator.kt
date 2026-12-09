package com.veiren.elderease.health

import com.veiren.elderease.ai.rag.DetectedLanguage
import com.veiren.elderease.data.UserSettingsSnapshot

enum class VitalSeverity {
    NORMAL,
    WATCH,
    URGENT
}

data class VitalsThresholdConfig(
    val lowSystolic: Int = 90,
    val lowDiastolic: Int = 60,
    val highSystolic: Int = 180,
    val highDiastolic: Int = 120,
    val lowHeartRate: Int = 45,
    val highHeartRate: Int = 120,
    val lowSpo2: Int = 92
) {
    companion object {
        fun fromSettings(settings: UserSettingsSnapshot): VitalsThresholdConfig = VitalsThresholdConfig(
            lowSystolic = settings.lowSystolicThreshold,
            lowDiastolic = settings.lowDiastolicThreshold,
            highSystolic = settings.highSystolicThreshold,
            highDiastolic = settings.highDiastolicThreshold,
            lowHeartRate = settings.lowHeartRateThreshold,
            highHeartRate = settings.highHeartRateThreshold,
            lowSpo2 = settings.lowSpo2Threshold
        )
    }
}

data class VitalEvaluation(
    val severity: VitalSeverity,
    val readingDisplay: String,
    val headline: String,
    val advice: String,
    val shouldTriggerCountdown: Boolean,
    val spokenCheckInEn: String,
    val spokenCheckInTaglish: String,
    val spokenCheckInCebuano: String
) {
    fun spokenForLanguage(language: DetectedLanguage): String = when (language) {
        DetectedLanguage.CEBUANO -> spokenCheckInCebuano
        DetectedLanguage.TAGALOG_TAGLISH -> spokenCheckInTaglish
        DetectedLanguage.ENGLISH -> spokenCheckInEn
    }
}

object VitalsSafetyEvaluator {

    fun evaluateBloodPressure(
        systolic: Int,
        diastolic: Int,
        alias: String? = null,
        config: VitalsThresholdConfig = VitalsThresholdConfig()
    ): VitalEvaluation {
        val namePrefix = if (!alias.isNullOrBlank()) "$alias, " else ""
        val display = "$systolic/$diastolic mmHg"

        return when {
            systolic < config.lowSystolic || diastolic < config.lowDiastolic -> VitalEvaluation(
                severity = VitalSeverity.URGENT,
                readingDisplay = display,
                headline = "Low Blood Pressure ($display)",
                advice = "Please sit or lie down safely right now, drink a glass of water slowly, and tap I'm Okay if you feel fine.",
                shouldTriggerCountdown = true,
                spokenCheckInEn = "${namePrefix}your blood pressure dropped to $systolic over $diastolic. Please sit or lie down safely. Are you okay? Tap I'm Okay, or I will alert your caregiver.",
                spokenCheckInTaglish = "${namePrefix}bumaba po ang blood pressure mo sa $systolic over $diastolic. Umupo o humiga muna po. Ayos ka lang ba? Pindutin ang I'm Okay kung maayos ka, o tatawag ako sa bantay mo.",
                spokenCheckInCebuano = "${namePrefix}niubos ang imong blood pressure sa $systolic over $diastolic. Lingkod o higda usa palihug. Okay ra ka? Pindota ang I'm Okay kung maayo ra ka, o motawag ko sa imong bantay."
            )

            systolic >= config.highSystolic || diastolic >= config.highDiastolic -> VitalEvaluation(
                severity = VitalSeverity.URGENT,
                readingDisplay = display,
                headline = "Very High Blood Pressure ($display)",
                advice = "Rest quietly and avoid sudden exertion. If you have chest pain, headache, or blurred vision, tap Call Caregiver Now.",
                shouldTriggerCountdown = true,
                spokenCheckInEn = "${namePrefix}your blood pressure is very high at $systolic over $diastolic. Please sit calmly and rest. Are you okay? Tap I'm Okay or I will alert your caregiver.",
                spokenCheckInTaglish = "${namePrefix}sobrang taas po ng blood pressure mo sa $systolic over $diastolic. Umupo at magpahinga muna po. Ayos ka lang ba? Pindutin ang I'm Okay kung maayos ka, o tatawag ako sa bantay mo.",
                spokenCheckInCebuano = "${namePrefix}taas kaayo ang imong blood pressure sa $systolic over $diastolic. Lingkod ug pahulay usa palihug. Okay ra ka? Pindota ang I'm Okay kung maayo ra ka, o motawag ko sa imong bantay."
            )

            systolic >= 140 || diastolic >= 90 -> VitalEvaluation(
                severity = VitalSeverity.WATCH,
                readingDisplay = display,
                headline = "Elevated Blood Pressure ($display)",
                advice = "Your blood pressure is mildly elevated. Rest for 10 minutes, check your medication schedule, and re-check.",
                shouldTriggerCountdown = false,
                spokenCheckInEn = "${namePrefix}your blood pressure is slightly elevated at $systolic over $diastolic. Please rest for a few minutes and re-check.",
                spokenCheckInTaglish = "${namePrefix}medyo mataas ang blood pressure mo sa $systolic over $diastolic. Magpahinga muna ng ilang minuto at i-check ulit.",
                spokenCheckInCebuano = "${namePrefix}medyo taas ang imong blood pressure sa $systolic over $diastolic. Pahulay usa og pila ka minuto ug sukda pag-usab."
            )

            else -> VitalEvaluation(
                severity = VitalSeverity.NORMAL,
                readingDisplay = display,
                headline = "Normal Blood Pressure ($display)",
                advice = "Your blood pressure looks steady and healthy.",
                shouldTriggerCountdown = false,
                spokenCheckInEn = "${namePrefix}your blood pressure is normal at $systolic over $diastolic.",
                spokenCheckInTaglish = "${namePrefix}normal ang blood pressure mo sa $systolic over $diastolic.",
                spokenCheckInCebuano = "${namePrefix}normal ang imong blood pressure sa $systolic over $diastolic."
            )
        }
    }

    fun evaluateHeartRate(
        bpm: Int,
        alias: String? = null,
        config: VitalsThresholdConfig = VitalsThresholdConfig()
    ): VitalEvaluation {
        val namePrefix = if (!alias.isNullOrBlank()) "$alias, " else ""
        val display = "$bpm bpm"

        return when {
            bpm < config.lowHeartRate || bpm > config.highHeartRate -> VitalEvaluation(
                severity = VitalSeverity.URGENT,
                readingDisplay = display,
                headline = if (bpm < config.lowHeartRate) "Low Heart Rate ($display)" else "High Heart Rate ($display)",
                advice = "Please sit down calmly and rest. Tap I'm Okay if you feel well, or we will alert your caregiver.",
                shouldTriggerCountdown = true,
                spokenCheckInEn = "${namePrefix}your heart rate is unusual at $bpm beats per minute. Please sit calmly. Are you okay?",
                spokenCheckInTaglish = "${namePrefix}kakaiba po ang tibok ng puso mo sa $bpm beats per minute. Umupo muna po at magpahinga. Ayos ka lang ba?",
                spokenCheckInCebuano = "${namePrefix}lahi ang pitik sa imong kasingkasing nga $bpm beats per minute. Lingkod usa ug pahulay. Okay ra ka?"
            )

            bpm < 55 || bpm > 100 -> VitalEvaluation(
                severity = VitalSeverity.WATCH,
                readingDisplay = display,
                headline = "Watch Heart Rate ($display)",
                advice = "Take a few slow breaths and re-check your pulse after resting.",
                shouldTriggerCountdown = false,
                spokenCheckInEn = "${namePrefix}your heart rate is $bpm beats per minute. Please rest and re-check.",
                spokenCheckInTaglish = "${namePrefix}ang tibok ng puso mo ay $bpm. Magpahinga muna at i-check ulit.",
                spokenCheckInCebuano = "${namePrefix}ang pitik sa imong kasingkasing kay $bpm. Pahulay usa ug sukda pag-usab."
            )

            else -> VitalEvaluation(
                severity = VitalSeverity.NORMAL,
                readingDisplay = display,
                headline = "Normal Heart Rate ($display)",
                advice = "Your resting heart rate is in a steady range.",
                shouldTriggerCountdown = false,
                spokenCheckInEn = "${namePrefix}your heart rate is normal at $bpm beats per minute.",
                spokenCheckInTaglish = "${namePrefix}normal ang tibok ng puso mo sa $bpm.",
                spokenCheckInCebuano = "${namePrefix}normal ang pitik sa imong kasingkasing nga $bpm."
            )
        }
    }

    fun evaluateSpo2(
        percent: Int,
        alias: String? = null,
        config: VitalsThresholdConfig = VitalsThresholdConfig()
    ): VitalEvaluation {
        val namePrefix = if (!alias.isNullOrBlank()) "$alias, " else ""
        val display = "$percent%"

        return when {
            percent < config.lowSpo2 -> VitalEvaluation(
                severity = VitalSeverity.URGENT,
                readingDisplay = display,
                headline = "Low Blood Oxygen ($display)",
                advice = "Sit upright and take slow deep breaths. Tap Call Caregiver Now if you feel short of breath.",
                shouldTriggerCountdown = true,
                spokenCheckInEn = "${namePrefix}your blood oxygen level is low at $percent percent. Please sit upright and breathe slowly. Are you okay?",
                spokenCheckInTaglish = "${namePrefix}mababa po ang oxygen level mo sa $percent percent. Umupo nang maayos at huminga nang malalim. Ayos ka lang ba?",
                spokenCheckInCebuano = "${namePrefix}ubos ang imong blood oxygen sa $percent percent. Lingkod og tarong ug ginhawa og lawom. Okay ra ka?"
            )

            percent <= 94 -> VitalEvaluation(
                severity = VitalSeverity.WATCH,
                readingDisplay = display,
                headline = "Borderline Oxygen ($display)",
                advice = "Warm your fingers, sit upright, and measure again in a minute.",
                shouldTriggerCountdown = false,
                spokenCheckInEn = "${namePrefix}your oxygen level is $percent percent. Please sit upright and check again.",
                spokenCheckInTaglish = "${namePrefix}ang oxygen level mo ay $percent percent. Umupo at i-check ulit.",
                spokenCheckInCebuano = "${namePrefix}ang imong oxygen level kay $percent percent. Lingkod ug sukda pag-usab."
            )

            else -> VitalEvaluation(
                severity = VitalSeverity.NORMAL,
                readingDisplay = display,
                headline = "Normal Blood Oxygen ($display)",
                advice = "Your blood oxygen level looks healthy.",
                shouldTriggerCountdown = false,
                spokenCheckInEn = "${namePrefix}your blood oxygen is normal at $percent percent.",
                spokenCheckInTaglish = "${namePrefix}normal ang oxygen level mo sa $percent percent.",
                spokenCheckInCebuano = "${namePrefix}normal ang imong blood oxygen sa $percent percent."
            )
        }
    }
}
