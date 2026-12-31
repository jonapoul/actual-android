plugins { id("aktual.module.kotlin") }

kotlin {
  commonMainDependencies {
    api(libs.kotlinx.datetime)
    api(project(":aktual-budget:model"))
    api(project(":aktual-core:utils"))
  }

  commonTestDependencies {
    implementation(project(":aktual-test"))
  }
}
