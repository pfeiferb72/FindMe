package at.findme.demo;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;

class DemoGuardTest {

    @Test
    void demoNurAufLokalenAdressen() {
        assertThat(DemoDataRunner.isLocal("http://localhost:8088")).isTrue();
        assertThat(DemoDataRunner.isLocal("http://127.0.0.1:8088")).isTrue();
        assertThat(DemoDataRunner.isLocal("https://findme.test")).isTrue();
        assertThat(DemoDataRunner.isLocal("http://213.167.227.253:8088")).isFalse();
        assertThat(DemoDataRunner.isLocal("https://findme.hnp-datatech.at")).isFalse();
        assertThat(DemoDataRunner.isLocal("kaputt")).isFalse();
    }
}
