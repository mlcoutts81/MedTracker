package com.coutts.medtracker

/**
 * Central application constants for privacy policy links and offline disclosures across flavors.
 */
object AppConstants {
  const val MEDTRACKER_PRIVACY_POLICY_URL: String =
    "https://mlcoutts81.github.io/medtracker-beta/privacy.html"

  const val SUPPLETRACK_PRIVACY_POLICY_URL: String =
    "https://mlcoutts81.github.io/suppletrack/"

  val PRIVACY_POLICY_URL: String
    get() = resolvePrivacyPolicyUrl(BuildConfig.IS_SUPPLEMENT_FLAVOR)

  val MEDICAL_DISCLAIMER_TEXT: String
    get() = resolveDisclaimerText(BuildConfig.IS_SUPPLEMENT_FLAVOR)

  val FIRST_INSTALL_DISCLAIMER_SUMMARY: String
    get() = resolveFirstInstallDisclaimerSummary(BuildConfig.IS_SUPPLEMENT_FLAVOR)

  fun resolvePrivacyPolicyUrl(isSupplementFlavor: Boolean): String =
    if (isSupplementFlavor) {
      SUPPLETRACK_PRIVACY_POLICY_URL
    } else {
      MEDTRACKER_PRIVACY_POLICY_URL
    }

  fun resolveDisclaimerText(isSupplementFlavor: Boolean): String =
    if (isSupplementFlavor) {
      "SuppleTrack is a personal vitamin, supplement, and daily wellness routine organizer. " +
        "It is not a medical device and does not provide medical, clinical, or nutritional advice. " +
        "Always check your supplement tub or bottle packaging for recommended daily serving sizes."
    } else {
      "MedTracker is a personal scheduling and adherence reminder aid, not a certified medical device. " +
        "It does not provide medical advice, clinical diagnoses, or drug-interaction checks. " +
        "Always verify scanned prescription details against your physical dispensing label and follow " +
        "the guidance of your doctor, pharmacist, or healthcare professional."
    }

  fun resolveFirstInstallDisclaimerSummary(isSupplementFlavor: Boolean): String =
    if (isSupplementFlavor) {
      "SuppleTrack is a personal supplement and daily wellness routine organizer, not a medical or clinical tool. " +
        "Always check your supplement tub or bottle label for serving guidance."
    } else {
      "MedTracker is a personal reminder aid, not a certified medical device or clinical advice tool. " +
        "Always verify scanned labels and follow your doctor or pharmacist's guidance."
    }
}
