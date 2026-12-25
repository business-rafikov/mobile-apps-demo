plugins {
    `kotlin-dsl`
}

group = "com.businessdatamanager.buildlogic"

dependencies {
    testImplementation(libs.junit)
}

gradlePlugin {
    plugins {
        register("domainProperties") {
            id = "bdm.domain-properties"
            implementationClass = "com.businessdatamanager.buildlogic.config.DomainPropertiesSettingsPlugin"
        }
    }
}
