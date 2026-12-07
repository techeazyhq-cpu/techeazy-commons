// Money and Indian GST, as plain value types with no framework: an amount that is exact at its currency's scale and rounded half up only
// where a caller says so, and the split of a tax into CGST and SGST (the supplier's state) or IGST (another state). First used by
// OneGreenHealth's invoices.
plugins {
    id("java-library")
}

dependencies {
    testImplementation(platform("org.junit:junit-bom:5.14.4"))
    testImplementation("org.junit.jupiter:junit-jupiter")
    testRuntimeOnly("org.junit.platform:junit-platform-launcher")
}
