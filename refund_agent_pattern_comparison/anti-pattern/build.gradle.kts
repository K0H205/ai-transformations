dependencies {
    implementation(project(":common"))
}

tasks.register<JavaExec>("run") {
    group = "application"
    mainClass.set("com.example.refundagent.antipattern.MainKt")
    classpath = sourceSets["main"].runtimeClasspath
}
