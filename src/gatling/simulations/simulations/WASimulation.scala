package simulations

import ccd.{CcdCaseType, CcdCaseTypes}
import io.gatling.commons.stats.assertion.Assertion
import io.gatling.core.Predef._
import io.gatling.core.controller.inject.open.OpenInjectionStep
import io.gatling.core.pause.PauseType
import io.gatling.core.scenario.Simulation
import io.gatling.core.structure.{ChainBuilder, ScenarioBuilder}
import io.gatling.http.Predef._
import utils._
import scenarios._

import scala.concurrent.duration._
import scala.util.Random

class WASimulation extends Simulation  {

  /* TEST TYPE DEFINITION */
	/* pipeline = nightly pipeline against the AAT environment (see the Jenkins_nightly file) */
	/* perftest (default) = performance test against the perftest environment */
	val testType = scala.util.Properties.envOrElse("TEST_TYPE", "perftest")

	//set the environment based on the test type
	val environment = testType match {
		case "perftest" => "perftest"
		case "pipeline" => "perftest"
		case _ => "**INVALID**"
	}

	/* ******************************** */
	/* ADDITIONAL COMMAND LINE ARGUMENT OPTIONS */
	val debugMode = System.getProperty("debug", "off") //runs a single user e.g. ./gradle gatlingRun -Ddebug=on (default: off)
  val createOnly = System.getProperty("createonly", "off")
  val env = System.getProperty("env", environment) //manually override the environment aat|perftest e.g. ./gradle gatlingRun -Denv=aat
	/* ******************************** */

  val feedTribunalUserData = csv("WA_TribunalUsers.csv").circular
  val feedIACUserData = csv("IACUserData.csv").circular
  val feedCivilUserData = csv("CivilUserData.csv").circular
  val feedCivilJudgeData = csv("CivilJudicialUserData.csv").circular
  val feedPRLUserData = csv("PRLUserData.csv").circular
  val feedPRLTribunalUsers = csv("PRLTribunalUserData.csv").circular
  val feedFPLUserData = csv("FPLUserData.csv").circular
  val feedWAFPLUserData = csv("WA_FPLCTSCUsers.csv").circular
  val feedETUserData = csv("ETUserData.csv").circular
  val feedSSCSUserData = csv("SSCSUserData.csv").circular
  val feedSTUserData = csv("STUserData.csv").circular
  val taskCancelListFeeder = csv("WA_TasksToCancel.csv")

  val randomFeeder = Iterator.continually(Map("cancel-percentage" -> Random.nextInt(100)))

  /* PERFORMANCE TEST CONFIGURATION */
	val iacTargetPerHour: Double = 700 //700
  val civilCompleteTargetPerHour: Double = 200 //200
  val prlTargetPerHour: Double = 130 //130
  val fplTargetPerHour: Double = 335 //335
  val etTargetPerHour: Double = 100 
  val sscsTargetPerHour: Double = 650 //650 
  val stTargetPerHour: Double = 50 //50
  val waTargetPerHour: Double = 1970
  val bailsTargetPerHour: Double = 120 //120
	val pcsTargetPerHour: Double = 130 //100
	val probateTargetPerHour: Double = 245 //245
	val frConsentedTargetPerHour: Double = 80 //80
	val tmSearchTargetPerHour: Double = 80

  val rampUpDurationMins = 5
	val rampDownDurationMins = 5
	val testDurationMins = 60 //60

	val numberOfPipelineUsers = 5 //5
	val pipelinePausesMillis: Long = 3000 //3 seconds

	//Determine the pause pattern to use:
	//Performance test = use the pauses defined in the scripts
	//Pipeline = override pauses in the script with a fixed value (pipelinePauseMillis)
	//Debug mode = disable all pauses
	val pauseOption: PauseType = debugMode match {
		case "off" if testType == "perftest" => constantPauses
		case "off" if testType == "pipeline" => constantPauses // customPauses(pipelinePausesMillis)
		case _ => constantPauses //disabledPauses
	}

  val httpProtocol = Environment.HttpProtocol
    .baseUrl(Environment.xuiBaseURL.replace("#{env}", s"${env}"))
    .doNotTrackHeader("1")
    .header("experimental", "true")

	before {
		println(s"Test Type: ${testType}")
		println(s"Test Environment: ${env}")
		println(s"Debug Mode: ${debugMode}")
	}

  /*===============================================================================================
  //New - e2e flows to negate the need for data prep
  ===============================================================================================*/

  def buildScenario(caseType: CcdCaseType, createTask: ChainBuilder, completeTask: ChainBuilder): ScenarioBuilder = {
    scenario(s"${caseType.name} - ${if (createOnly == "off") "Create & Complete Tasks" else "Create Tasks Only"}")
      .exitBlockOnFail {
        exec(_.set("env", env).set("caseType", caseType.caseTypeId))
        .exec(createTask)
        .doIf(createOnly == "off") {
          exec(completeTask)
        }
      }
    }

	def buildScenario2(caseType: CcdCaseType, createTask: ChainBuilder, completeTask: ChainBuilder): ScenarioBuilder = {
		scenario(s"${caseType.name} - Probate TM Search Case ID")
			.exitBlockOnFail {
				exec(_.set("env", env).set("caseType", caseType.caseTypeId))
				.exec(createTask)
				.exec(completeTask)
			}
	}

  val IACScenario = buildScenario(CcdCaseTypes.IA_Asylum, iac.CreateTaskIAC.execute, iac.ActionTaskIAC.execute)
  val PRLScenario = buildScenario(CcdCaseTypes.PRIVATELAW_PRLAPPS, prl.CreateTaskPRL.execute, prl.ActionTaskPRL.execute)
  val ETScenario = buildScenario(CcdCaseTypes.EMPLOYMENT_EnglandWales, et.CreateTaskET.execute, et.ActionTaskET.execute)
  val FPLScenario = buildScenario(CcdCaseTypes.PUBLICLAW_CARE_SUPERVISION_EPO, fpl.CreateTaskFPL.execute, fpl.ActionTaskFPL.execute)
  val CivilScenario = buildScenario(CcdCaseTypes.CIVIL_CIVIL, civil.CreateTaskCivil.execute, civil.ActionTaskCivil.execute)
  val STScenario = buildScenario(CcdCaseTypes.ST_CIC_CriminalInjuriesCompensation, st.CreateTaskST.execute, st.ActionTaskST.execute)
  val SSCSScenario = buildScenario(CcdCaseTypes.SSCS_Benefit, sscs.CreateTaskSSCS.execute, sscs.ActionTaskSSCS.execute)
  val BailsScenario = buildScenario(CcdCaseTypes.IA_Bail, bails.CreateTaskBails.execute, bails.ActionTaskBails.execute)
  val WAScenario = buildScenario(CcdCaseTypes.WA_WaCaseType, wa.CreateTaskWA.execute, wa.ActionTaskWA.execute)
	val PCSScenario = buildScenario(CcdCaseTypes.PCS_PCS, pcs.CreateTaskPCS.execute, pcs.ActionTaskPCS.execute)
	val ProbateScenario = buildScenario(CcdCaseTypes.PROBATE_GrantOfRepresentation, probate.CreateTaskProbate.execute, probate.ActionTaskProbate.execute)
	val FRConsentedScenario = buildScenario(CcdCaseTypes.DIVORCE_FinancialRemedyMVP2, fr.CreateTaskFRConsented.execute, fr.ActionTaskFRConsented.execute)
	val TMSearchCaseId = buildScenario2(CcdCaseTypes.PROBATE_GrantOfRepresentation, probate.CreateTaskProbate.execute, probate.ActionTaskProbate.HandleSupplementaryEvidence)

  //Debugging/Data Gen journeys - NOT USED FOR PERF TESTING!
  /*
    val getTaskFromCamunda = scenario("Camunda Get Task")
      .exec(_.set("env", s"${env}"))
      .exec(S2S.s2s("wa_task_management_api"))
      .repeat(8239) {
        exec(wataskmanagement.CamundaGetCase)
      }

    val cancelTaskInTM = scenario("TM - Cancel Task")
      .exec(_.set("env", s"${env}"))
      .feed(feedSeniorTribunalUsers)
      .exec(S2S.s2s("wa_task_management_api"))
  //    .exec(IdamLogin.GetIdamToken)
      .repeat(16605) {
        feed(taskCancelListFeeder)
        .exec(wataskmanagement.CancelTask)
      }
  */

  /*===============================================================================================
  * Simulation Configuration
  ===============================================================================================*/

  def simulationProfile(simulationType: String, userPerHourRate: Double, numberOfPipelineUsers: Double): Seq[OpenInjectionStep] = {
    val userPerSecRate = userPerHourRate / 3600
    simulationType match {
      case "perftest" =>
        if (debugMode == "off") {
          Seq(
            rampUsersPerSec(0.00) to (userPerSecRate) during (rampUpDurationMins.minutes),
            constantUsersPerSec(userPerSecRate) during (testDurationMins.minutes),
            rampUsersPerSec(userPerSecRate) to (0.00) during (rampDownDurationMins.minutes)
          )
        }
        else {
          Seq(atOnceUsers(1))
        }
      case "pipeline" =>
        Seq(rampUsers(numberOfPipelineUsers.toInt) during (2.minutes))
      case _ =>
        Seq(nothingFor(0))
    }
  }

	//defines the test assertions, based on the test type
	def assertions(simulationType: String): Seq[Assertion] = {
		simulationType match {
			case "perftest" | "pipeline" =>
				if (debugMode == "off") {
					Seq(global.successfulRequests.percent.gte(95),
						details("XUI_RequestRespondentEvidence_Submit").successfulRequests.percent.gte(80),
						details("XUI_AddCaseNumber_Submit").successfulRequests.percent.gte(80),
						details("XUI_JudicialSDO_Submit_Request").successfulRequests.percent.gte(80),
						details("XUI_ReplyToMessage_Submit").successfulRequests.percent.gte(80),
						details("XUI_SubmitAcceptance").successfulRequests.percent.gte(80),
						details("XUI_PCS_CreateNewHearing_CompleteTask").successfulRequests.percent.gte(80),
						details("XUI_Probate_EscalateToRegistrar_Submit").successfulRequests.percent.gte(80),
						details("XUI_FRConsented_AttachScannedDocument_Submit").successfulRequests.percent.gte(80)
					)
				}
				else {
					Seq(global.successfulRequests.percent.is(100))
				}

			case _ =>
				Seq()
		}
	}

  setUp(
    STScenario.inject(simulationProfile(testType, stTargetPerHour, numberOfPipelineUsers)).pauses(pauseOption),
    IACScenario.inject(simulationProfile(testType, iacTargetPerHour, numberOfPipelineUsers)).pauses(pauseOption),
    ETScenario.inject(simulationProfile(testType, etTargetPerHour, numberOfPipelineUsers)).pauses(pauseOption),
    FPLScenario.inject(simulationProfile(testType, fplTargetPerHour, numberOfPipelineUsers)).pauses(pauseOption),
    CivilScenario.inject(simulationProfile(testType, civilCompleteTargetPerHour, numberOfPipelineUsers)).pauses(pauseOption),
    PRLScenario.inject(simulationProfile(testType, prlTargetPerHour, numberOfPipelineUsers)).pauses(pauseOption),
    BailsScenario.inject(simulationProfile(testType, bailsTargetPerHour, numberOfPipelineUsers)).pauses(pauseOption),
		PCSScenario.inject(simulationProfile(testType, pcsTargetPerHour, numberOfPipelineUsers)).pauses(pauseOption),
		ProbateScenario.inject(simulationProfile(testType, probateTargetPerHour, numberOfPipelineUsers)).pauses(pauseOption),
		FRConsentedScenario.inject(simulationProfile(testType, frConsentedTargetPerHour, numberOfPipelineUsers)).pauses(pauseOption),

		TMSearchCaseId.inject(simulationProfile(testType, tmSearchTargetPerHour, numberOfPipelineUsers)).pauses(pauseOption),
//		WAScenario.inject(simulationProfile(testType, waTargetPerHour, numberOfPipelineUsers)).pauses(pauseOption), // Only used for specific WA/TM ticket testing
//		SSCSScenario.inject(simulationProfile(testType, sscsTargetPerHour, numberOfPipelineUsers)).pauses(pauseOption), //Not onboarded so currently disabled - 4th August 2025

    //Not used for testing
    // getTaskFromCamunda.inject(rampUsers(1) during (1 minute))
    // cancelTaskInTM.inject(rampUsers(1) during (1 minute))
  )
    .maxDuration(75.minutes)
    .protocols(httpProtocol)
}
