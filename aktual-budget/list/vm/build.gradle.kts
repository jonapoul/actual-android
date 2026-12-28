plugins { id("aktual.module.viewmodel") }

kotlin {
  commonMainDependencies {
    api(libs.okio)
    api(project(":aktual-api"))
    api(project(":aktual-di:runlevel"))
    api(project(":aktual-prefs"))
    api(project(":aktual-users"))
    implementation(libs.ktor.core)
    implementation(libs.ktor.serialization.core)
  }

  commonTestDependencies {
    implementation(libs.androidx.datastore.core)
    implementation(libs.kotlinx.datetime)
    implementation(libs.kotlinx.serialization.json)
    implementation(libs.ktor.test)
    implementation(project(":aktual-api:impl"))
    implementation(project(":aktual-prefs:impl"))
    implementation(project(":aktual-test:api"))
  }
}
