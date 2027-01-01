package com.wangzan101.mika.setup.ui

/** First-run steps for the Skydive-only console: welcome, then phone setup. */
enum class OnboardingStep { Welcome, Phone }

object Onboarding {
    data class Inputs(
        val phoneNeeded: Boolean,
        val phoneGuideSeen: Boolean,
    )

    fun start(i: Inputs): OnboardingStep? = when {
        i.phoneNeeded && !i.phoneGuideSeen -> OnboardingStep.Welcome
        else -> null
    }

    fun next(step: OnboardingStep, i: Inputs): OnboardingStep? = when (step) {
        OnboardingStep.Welcome -> if (i.phoneNeeded && !i.phoneGuideSeen) OnboardingStep.Phone else null
        OnboardingStep.Phone -> null
    }

    fun dot(step: OnboardingStep): Int = step.ordinal
    const val DOTS = 2
}
