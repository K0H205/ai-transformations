dependencies {
    implementation(project(":common"))
    implementation(project(":anti-pattern"))
    implementation(project(":good-pattern"))
    implementation("org.yaml:snakeyaml:2.2")
}

tasks.register<JavaExec>("run") {
    group = "application"
    mainClass.set("com.example.refundagent.eval.MainKt")
    classpath = sourceSets["main"].runtimeClasspath
}
