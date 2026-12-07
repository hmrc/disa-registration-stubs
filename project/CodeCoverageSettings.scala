import sbt.Setting
import scoverage.ScoverageKeys

object CodeCoverageSettings {

  private val excludedPackages: Seq[String] = Seq(
    "<empty>",
    "Reverse.*",
    "uk.gov.hmrc.BuildInfo",
    "app.*",
    "prod.*",
    ".*Routes.*",
    "testOnly.*",
    "testOnlyDoNotUseInAppConf.*",
    "uk.gov.hmrc.disaregistrationstubs.models.EnrolmentSubmissionResponse",
    "uk.gov.hmrc.disaregistrationstubs.models.GrsCreateJourneyRequest",
    "uk.gov.hmrc.disaregistrationstubs.models.Labels",
    "uk.gov.hmrc.disaregistrationstubs.models.ServiceLabel",
    "uk.gov.hmrc.disaregistrationstubs.models.TaxEnrolmentCallbackRequest",
    "uk.gov.hmrc.disaregistrationstubs.models.TaxEnrolmentSubscriberRequest",
    "uk.gov.hmrc.disaregistrationstubs.models.TaxEnrollmentSubs",
    "uk.gov.hmrc.disaregistrationstubs.models.groupIdIdentifier",
    "uk.gov.hmrc.disaregistrationstubs.models.addresslookup.Address",
    "uk.gov.hmrc.disaregistrationstubs.models.addresslookup.Country",
    "uk.gov.hmrc.disaregistrationstubs.models.addresslookup.LocalCustodian",
    "uk.gov.hmrc.disaregistrationstubs.models.emailverification.SendCodeResult",
    "uk.gov.hmrc.disaregistrationstubs.models.emailverification.SendCodeV2Request",
    "uk.gov.hmrc.disaregistrationstubs.models.emailverification.VerifyCodeResult",
    "uk.gov.hmrc.disaregistrationstubs.models.emailverification.VerifyCodeV2Request"
  )

  val settings: Seq[Setting[?]] = Seq(
    ScoverageKeys.coverageExcludedPackages := excludedPackages.mkString(";"),
    ScoverageKeys.coverageMinimumStmtTotal := 90,
    ScoverageKeys.coverageFailOnMinimum := true,
    ScoverageKeys.coverageHighlighting := true
  )
}
