import play.sbt.PlayImport.{PlayKeys, *}
import sbt.*
import sbt.Keys.*
import uk.gov.hmrc.DefaultBuildSettings
import uk.gov.hmrc.DefaultBuildSettings.*
import uk.gov.hmrc.sbtdistributables.SbtDistributablesPlugin
import uk.gov.hmrc.versioning.SbtGitVersioning.autoImport.majorVersion

val appName = "business-rates-authorisation"

ThisBuild / majorVersion := 0
ThisBuild / scalaVersion := "3.3.7"

ThisBuild / scalacOptions += "-Wconf:msg=Flag.*repeatedly:s"

ThisBuild / excludeDependencies ++= Seq(
  // As of Play 3.0, groupId has changed to org.playframework; exclude transitive dependencies to the old artifacts
  // Specifically affects play-json-extensions dependency
  ExclusionRule(organization = "com.typesafe.play")
)

lazy val scoverageSettings = {
  // Semicolon-separated list of regexs matching classes to exclude
  import scoverage.ScoverageKeys
  Seq(
    ScoverageKeys.coverageExcludedPackages := "<empty>;.*Reverse.*;views.*;config.*;poc.view.*;" +
      "poc.config.*;.*(AuthService|BuildInfo|Routes).*;businessrates.authorisation.config.*;" +
      "businessrates.authorisation.models.*",
    ScoverageKeys.coverageMinimumStmtTotal := 81,
    ScoverageKeys.coverageFailOnMinimum := false,
    ScoverageKeys.coverageHighlighting := true
  )
}

lazy val playSettings = Seq()

lazy val microservice = Project(appName, file("."))
  .enablePlugins(play.sbt.PlayScala, SbtDistributablesPlugin)
  .settings(playSettings ++ scoverageSettings: _*)
  .settings(scalaSettings: _*)
  .settings(defaultSettings(): _*)
  .settings(PlayKeys.playDefaultPort := 9525)
  .settings(
    Test / fork := true,
    libraryDependencies ++= compileDependencies ++ testDependencies,
    retrieveManaged := true
  )
  .settings(scalacOptions ++= Seq("-Wconf:msg=unused&src=routes/.*:s", "-Wconf:msg=unused&src=conf/.*:s"))

lazy val it = project
  .enablePlugins(PlayScala)
  .dependsOn(microservice % "test->test") // the "test->test" allows reusing test code and test dependencies
  .settings(DefaultBuildSettings.itSettings())
  .settings(libraryDependencies ++= testDependencies)
  .settings(Test / classLoaderLayeringStrategy := ClassLoaderLayeringStrategy.AllLibraryJars)
  .disablePlugins(sbt.plugins.JUnitXmlReportPlugin)

val bootstrapPlayVersion = "10.9.0"

lazy val compileDependencies = Seq(
  ws,
  "uk.gov.hmrc"       %% "bootstrap-backend-play-30" % bootstrapPlayVersion,
  "org.typelevel"     %% "cats-core"                 % "2.13.0",
  "uk.gov.hmrc.mongo" %% "hmrc-mongo-play-30"        % "2.14.0"
)

lazy val testDependencies = Seq(
  "uk.gov.hmrc"    %% "bootstrap-test-play-30" % bootstrapPlayVersion % Test,
  "org.scalacheck" %% "scalacheck"             % "1.20.0"             % Test
)

ThisBuild / scalacOptions ++= Seq(
  "-unchecked",
  "-deprecation",
  "-feature",
  "-Wconf:msg=Unused import:s,msg=.*defaultPrefix in class Routes is never used:s"
)
addCommandAlias(
  "precommit",
  ";reload;coverage;scalafmt;Test/scalafmt;it/Test/scalafmt;test;it/Test/test;coverageReport"
)
