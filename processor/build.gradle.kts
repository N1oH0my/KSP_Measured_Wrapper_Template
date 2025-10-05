plugins {
    kotlin("jvm")
}

val kspVersion: String by project

dependencies {
    implementation("com.squareup:kotlinpoet:2.1.0")
    implementation("com.squareup:kotlinpoet-ksp:2.1.0")
    implementation("com.google.devtools.ksp:symbol-processing-api:$kspVersion")
    implementation(project(":annotations"))
}