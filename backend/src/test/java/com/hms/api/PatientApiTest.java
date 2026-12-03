package com.hms.api;

import com.hms.entity.Hospital;
import com.hms.entity.User;
import com.hms.repository.HospitalRepository;
import com.hms.repository.HospitalSettingRepository;
import com.hms.repository.UserRepository;
import com.hms.security.JwtUtil;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.client.TestRestTemplate;
import org.springframework.http.*;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.context.ActiveProfiles;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * API-level test for the business-critical **patient registration** workflow, driven over HTTP
 * against the real controller -> service -> repository stack (H2, fast tier). Covers success,
 * validation failure, retrieval, pagination and the auth boundary — success AND failure paths.
 *
 * Complements CrossTenantIsolationTest (which covers cross-tenant access) — here we prove the
 * happy path and input validation for a single tenant.
 */
// Keep the live HTTP context's authentication fixtures independent of other JPA contexts.
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT, properties =
        "spring.datasource.url=jdbc:h2:mem:patient_api_test;MODE=MySQL;NON_KEYWORDS=VALUE;DB_CLOSE_DELAY=-1;DB_CLOSE_ON_EXIT=FALSE")
@ActiveProfiles("test")
class PatientApiTest {

    @Autowired TestRestTemplate rest;
    @Autowired JwtUtil jwtUtil;
    @Autowired HospitalRepository hospitalRepository;
    @Autowired HospitalSettingRepository hospitalSettingRepository;
    @Autowired UserRepository userRepository;
    @Autowired PasswordEncoder passwordEncoder;

    private static final List<String> MODULES =
            List.of("OPD", "IPD", "PHARMACY", "BILLING", "NURSING", "APPOINTMENTS");

    private String token;

    @BeforeEach
    void setUp() {
        Hospital h = new Hospital();
        h.setName("API Test Hospital");
        h.setCustomId("HID-" + System.nanoTime());
        h.setSubscriptionStatus("ACTIVE");
        h.setIsActive(true);
        h.setModules(MODULES);
        h.setIsSingleDoctor(false);
        hospital = hospitalRepository.save(h);
        long hid = hospital.getId();
        User user = new User();
        user.setEmail("admin-" + hid + "@apitest.com");
        user.setPassword(passwordEncoder.encode("ApiTestPassword!123"));
        user.setName("API Test Admin");
        user.setRole("HOSPITAL_ADMIN");
        user.setHospitalId(hid);
        user.setIsActive(true);
        user = userRepository.saveAndFlush(user);
        token = jwtUtil.generateToken(user.getId(), user.getEmail(), user.getRole(), hid,
                MODULES, null, "HOSPITAL", null, user.getTokenVersion());
    }

    private Hospital hospital;

    /** A real, active DOCTOR: the JWT filter checks the user's token version, so it must exist. */
    private HttpHeaders doctorAuth() {
        com.hms.entity.User d = new com.hms.entity.User();
        d.setEmail("doc-" + System.nanoTime() + "@apitest.com");
        d.setPassword("{noop}x");
        d.setName("Dr Front Desk");
        d.setRole("DOCTOR");
        d.setHospitalId(hospital.getId());
        d.setIsActive(true);
        d = userRepository.save(d);
        HttpHeaders h = new HttpHeaders();
        h.setBearerAuth(jwtUtil.generateToken(d.getId(), d.getEmail(), d.getRole(), hospital.getId(),
                MODULES, null, "HOSPITAL", null, d.getTokenVersion()));
        h.setContentType(MediaType.APPLICATION_JSON);
        return h;
    }

    private void setReceptionMode(String mode) {
        com.hms.entity.HospitalSetting s = new com.hms.entity.HospitalSetting();
        s.setHospital(hospital);
        s.setReceptionMode(mode);
        if ("SOLO".equals(mode)) s.setBillingHandler("DOCTOR");
        hospitalSettingRepository.save(s);
    }

    private static final String DOCTOR_PATIENT =
            "{\"name\":\"Front Desk Doc\",\"dateOfBirth\":\"1990-01-01\",\"gender\":\"FEMALE\",\"phone\":\"9900112244\",\"privacyConsent\":{\"status\":\"GIVEN\",\"givenBy\":\"PATIENT\",\"language\":\"EN\"}}";

    /**
     * A doctor may register a walk-in in every reception mode, so their OPD visit can be opened.
     * (Editing patient details stays with the front desk under HAS_RECEPTIONIST.)
     */
    @Test
    void registerPatient_doctorUnderHasReceptionist_succeeds() {
        // No settings row at all: the transient default is HAS_RECEPTIONIST.
        ResponseEntity<String> res = rest.exchange("/hospital/patients", HttpMethod.POST,
                new HttpEntity<>(DOCTOR_PATIENT, doctorAuth()), String.class);
        assertThat(res.getStatusCode()).isEqualTo(HttpStatus.OK);
    }

    @Test
    void registerPatient_doctorUnderBoth_succeeds() {
        setReceptionMode("BOTH");
        ResponseEntity<String> res = rest.exchange("/hospital/patients", HttpMethod.POST,
                new HttpEntity<>(DOCTOR_PATIENT, doctorAuth()), String.class);
        assertThat(res.getStatusCode().is2xxSuccessful()).as(res.getBody()).isTrue();
        assertThat(res.getBody()).contains("Front Desk Doc");
    }

    @Test
    void registerPatient_doctorUnderSolo_succeeds() {
        setReceptionMode("SOLO");
        ResponseEntity<String> res = rest.exchange("/hospital/patients", HttpMethod.POST,
                new HttpEntity<>(DOCTOR_PATIENT, doctorAuth()), String.class);
        assertThat(res.getStatusCode().is2xxSuccessful()).as(res.getBody()).isTrue();
    }

    private HttpHeaders auth() {
        HttpHeaders h = new HttpHeaders();
        h.setBearerAuth(token);
        h.setContentType(MediaType.APPLICATION_JSON);
        return h;
    }

    @Test
    void registerPatient_validPayload_succeeds() {
        String body = "{\"name\":\"Ramesh Kumar\",\"dateOfBirth\":\"1980-06-15\",\"gender\":\"MALE\",\"phone\":\"9900112233\",\"address\":\"MG Road\",\"privacyConsent\":{\"status\":\"GIVEN\",\"givenBy\":\"PATIENT\",\"language\":\"EN\"}}";
        ResponseEntity<String> res = rest.exchange("/hospital/patients", HttpMethod.POST,
                new HttpEntity<>(body, auth()), String.class);

        assertThat(res.getStatusCode().is2xxSuccessful()).as("register should succeed").isTrue();
        assertThat(res.getBody()).contains("Ramesh Kumar").contains("publicId");
        // The BCrypt/secret fields must never be echoed back.
        assertThat(res.getBody()).doesNotContain("password");
    }

    @Autowired com.hms.repository.PatientConsentRepository patientConsentRepository;
    @Autowired com.hms.repository.PatientPrivacyNoticeRepository patientPrivacyNoticeRepository;

    /** DPDP Phase 2: registering a patient records the privacy-consent choice, or refuses without one. */
    @Test
    void registerPatient_recordsPrivacyConsent_andRefusesWithoutAChoice() {
        String noChoice = "{\"name\":\"No Choice\",\"dateOfBirth\":\"1985-01-01\",\"gender\":\"MALE\",\"phone\":\"9900112255\"}";
        ResponseEntity<String> refused = rest.exchange("/hospital/patients", HttpMethod.POST,
                new HttpEntity<>(noChoice, auth()), String.class);
        assertThat(refused.getStatusCode().value()).isEqualTo(400);
        assertThat(refused.getBody()).contains("privacy consent");

        String childAlone = "{\"name\":\"Child\",\"dateOfBirth\":\"" + java.time.LocalDate.now().minusYears(8)
                + "\",\"gender\":\"FEMALE\",\"phone\":\"9900112266\","
                + "\"privacyConsent\":{\"status\":\"GIVEN\",\"givenBy\":\"PATIENT\"}}";
        assertThat(rest.exchange("/hospital/patients", HttpMethod.POST, new HttpEntity<>(childAlone, auth()),
                String.class).getStatusCode().value()).isEqualTo(400);

        String guardian = "{\"name\":\"Child Two\",\"dateOfBirth\":\"" + java.time.LocalDate.now().minusYears(8)
                + "\",\"gender\":\"FEMALE\",\"phone\":\"9900112277\","
                + "\"privacyConsent\":{\"status\":\"GIVEN\",\"givenBy\":\"GUARDIAN\","
                + "\"guardianName\":\"Asha Rao\",\"guardianRelation\":\"Mother\",\"language\":\"MR\"}}";
        ResponseEntity<String> ok = rest.exchange("/hospital/patients", HttpMethod.POST,
                new HttpEntity<>(guardian, auth()), String.class);
        assertThat(ok.getStatusCode().is2xxSuccessful()).isTrue();

        var notice = patientPrivacyNoticeRepository.findFirstByHospitalIdAndStatus(hospital.getId(), "PUBLISHED");
        assertThat(notice).as("the standard notice is published on first use").isPresent();
        assertThat(notice.get().getContentMr()).contains("API Test Hospital");
        var rows = patientConsentRepository.findAll().stream()
                .filter(c -> c.getHospitalId().equals(hospital.getId())).toList();
        assertThat(rows).hasSize(1);
        assertThat(rows.get(0).getStatus()).isEqualTo("GIVEN");
        assertThat(rows.get(0).getGuardianName()).isEqualTo("Asha Rao");
        assertThat(rows.get(0).getLanguage()).isEqualTo("MR");
        assertThat(rows.get(0).getNoticeVersion()).isEqualTo(1);

        String emergency = "{\"name\":\"Emergency Case\",\"dateOfBirth\":\"1970-01-01\",\"gender\":\"MALE\","
                + "\"phone\":\"9900112288\",\"privacyConsent\":{\"status\":\"PENDING\"}}";
        assertThat(rest.exchange("/hospital/patients", HttpMethod.POST, new HttpEntity<>(emergency, auth()),
                String.class).getStatusCode().is2xxSuccessful()).isTrue();
    }

    /** DPDP Phase 3: a rights request is logged against the patient, worked and closed with an outcome. */
    @Test
    void privacyRequest_lifecycle_overHttp() {
        String body = "{\"name\":\"Rights Patient\",\"dateOfBirth\":\"1975-03-03\",\"gender\":\"MALE\","
                + "\"phone\":\"9900113344\",\"privacyConsent\":{\"status\":\"GIVEN\",\"givenBy\":\"PATIENT\"}}";
        ResponseEntity<String> created = rest.exchange("/hospital/patients", HttpMethod.POST,
                new HttpEntity<>(body, auth()), String.class);
        assertThat(created.getStatusCode().is2xxSuccessful()).isTrue();
        String publicId = com.jayway.jsonpath.JsonPath.read(created.getBody(), "$.publicId");

        String nomination = "{\"patientId\":\"" + publicId + "\",\"type\":\"NOMINATION\","
                + "\"requesterName\":\"Rights Patient\",\"requesterRelation\":\"SELF\","
                + "\"details\":\"Nominate my daughter\",\"nomineeName\":\"Priya\",\"nomineeRelation\":\"Daughter\"}";
        ResponseEntity<String> logged = rest.exchange("/hospital/privacy/requests", HttpMethod.POST,
                new HttpEntity<>(nomination, auth()), String.class);
        assertThat(logged.getStatusCode().is2xxSuccessful()).as(logged.getBody()).isTrue();
        Integer id = com.jayway.jsonpath.JsonPath.read(logged.getBody(), "$.data.id");

        ResponseEntity<String> open = rest.exchange("/hospital/privacy/requests?view=OPEN", HttpMethod.GET,
                new HttpEntity<>(auth()), String.class);
        assertThat(open.getBody()).contains("Nominate my daughter");
        assertThat((Integer) com.jayway.jsonpath.JsonPath.read(open.getBody(), "$.data.openCount")).isEqualTo(1);

        ResponseEntity<String> closed = rest.exchange("/hospital/privacy/requests/" + id + "/status", HttpMethod.POST,
                new HttpEntity<>("{\"status\":\"COMPLETED\",\"note\":\"Nominee recorded\"}", auth()), String.class);
        assertThat(closed.getStatusCode().is2xxSuccessful()).as(closed.getBody()).isTrue();

        ResponseEntity<String> mine = rest.exchange("/hospital/patients/" + publicId + "/privacy-requests",
                HttpMethod.GET, new HttpEntity<>(auth()), String.class);
        assertThat(mine.getBody()).contains("\"nominee\":{\"name\":\"Priya\"");
        assertThat(mine.getBody()).contains("COMPLETED");
    }

    /** DPDP Phase 4: the Super Admin's exit export is a real ZIP of this facility's data, without secrets. */
    @Test
    void facilityExport_zipsTheFacilitysTables_withoutPasswords_andNeedsAReason() throws Exception {
        String body = "{\"name\":\"Export Patient\",\"dateOfBirth\":\"1970-02-02\",\"gender\":\"MALE\","
                + "\"phone\":\"9900115566\",\"privacyConsent\":{\"status\":\"GIVEN\",\"givenBy\":\"PATIENT\"}}";
        assertThat(rest.exchange("/hospital/patients", HttpMethod.POST, new HttpEntity<>(body, auth()), String.class)
                .getStatusCode().is2xxSuccessful()).isTrue();

        com.hms.entity.User su = new com.hms.entity.User();
        su.setEmail("sa-" + System.nanoTime() + "@apitest.com");
        su.setPassword("{noop}x");
        su.setName("Super");
        su.setRole("SUPER_ADMIN");
        su.setIsActive(true);
        su = userRepository.save(su);
        HttpHeaders sa = new HttpHeaders();
        sa.setBearerAuth(jwtUtil.generateToken(su.getId(), su.getEmail(), "SUPER_ADMIN", null, List.of(), null, null,
                List.of(), su.getTokenVersion()));

        String url = "/platform/hospitals/" + hospital.getPublicId() + "/export";
        assertThat(rest.exchange(url + "?reason=x", HttpMethod.GET, new HttpEntity<>(sa), String.class)
                .getStatusCode().value()).isEqualTo(400);
        assertThat(rest.exchange(url + "?reason=Client+leaving", HttpMethod.GET, new HttpEntity<>(auth()), String.class)
                .getStatusCode().value()).as("a facility admin cannot export").isIn(401, 403);

        ResponseEntity<byte[]> zip = rest.exchange(url + "?reason=Client+leaving", HttpMethod.GET,
                new HttpEntity<>(sa), byte[].class);
        assertThat(zip.getStatusCode().is2xxSuccessful()).isTrue();
        java.util.Map<String, String> files = new java.util.HashMap<>();
        try (var in = new java.util.zip.ZipInputStream(new java.io.ByteArrayInputStream(zip.getBody()))) {
            java.util.zip.ZipEntry e;
            while ((e = in.getNextEntry()) != null) {
                files.put(e.getName(), new String(in.readAllBytes(), java.nio.charset.StandardCharsets.UTF_8));
            }
        }
        assertThat(files).containsKeys("README.txt", "hospitals.csv", "patients.csv", "users.csv", "patient_consents.csv");
        assertThat(files.get("patients.csv")).contains("Export Patient");
        assertThat(files.get("users.csv")).contains("admin-" + hospital.getId()).doesNotContain("password");
        assertThat(files.get("README.txt")).contains("patients: 1");
    }

    @Autowired com.hms.repository.PatientDocumentRepository patientDocumentRepository;
    @Autowired com.hms.service.storage.ClinicalDocumentStorage clinicalDocumentStorage;
    @Autowired com.hms.repository.PatientRepository patientRepository;

    /**
     * The exit export carries the uploaded files themselves, and lists any it could not read.
     * Linux only, like LocalVpsClinicalDocumentStorageTest: storing a document needs a
     * SecureDirectoryStream, which macOS does not provide (CI runs on Linux).
     */
    @Test
    @org.junit.jupiter.api.condition.EnabledOnOs(org.junit.jupiter.api.condition.OS.LINUX)
    void facilityExport_includesUploadedFiles() throws Exception {
        String body = "{\"name\":\"Doc Patient\",\"dateOfBirth\":\"1970-02-02\",\"gender\":\"MALE\","
                + "\"phone\":\"9900117788\",\"privacyConsent\":{\"status\":\"GIVEN\",\"givenBy\":\"PATIENT\"}}";
        rest.exchange("/hospital/patients", HttpMethod.POST, new HttpEntity<>(body, auth()), String.class);
        Long patientId = patientRepository.findByPhoneAndHospitalIdAndIsActiveTrue("9900117788", hospital.getId())
                .stream().findFirst().orElseThrow().getId();
        byte[] pdf = "%PDF-1.4 report".getBytes(java.nio.charset.StandardCharsets.UTF_8);
        var stored = clinicalDocumentStorage.store("h" + hospital.getId(), "p" + patientId, "pdf",
                new java.io.ByteArrayInputStream(pdf), pdf.length);
        for (String key : List.of(stored.storageKey(), "missing/key.pdf")) {
            com.hms.entity.PatientDocument d = new com.hms.entity.PatientDocument();
            d.setPublicId("DOC-" + System.nanoTime());
            d.setHospitalId(hospital.getId());
            d.setPatientId(patientId);
            d.setDocumentType("LAB_REPORT");
            d.setTitle("CBC");
            d.setOriginalFileName("cbc report.pdf");
            d.setMimeType("application/pdf");
            d.setFileSizeBytes((long) pdf.length);
            d.setStorageKey(key);
            d.setIsActive(true);
            d.setCreatedAt(java.time.LocalDateTime.now(java.time.ZoneId.systemDefault()));
            patientDocumentRepository.save(d);
        }

        com.hms.entity.User su = new com.hms.entity.User();
        su.setEmail("sa2-" + System.nanoTime() + "@apitest.com");
        su.setPassword("{noop}x");
        su.setName("Super");
        su.setRole("SUPER_ADMIN");
        su.setIsActive(true);
        su = userRepository.save(su);
        HttpHeaders sa = new HttpHeaders();
        sa.setBearerAuth(jwtUtil.generateToken(su.getId(), su.getEmail(), "SUPER_ADMIN", null, List.of(), null, null,
                List.of(), su.getTokenVersion()));
        ResponseEntity<byte[]> zip = rest.exchange("/platform/hospitals/" + hospital.getPublicId()
                + "/export?reason=Client+leaving", HttpMethod.GET, new HttpEntity<>(sa), byte[].class);
        java.util.Map<String, byte[]> files = new java.util.HashMap<>();
        try (var in = new java.util.zip.ZipInputStream(new java.io.ByteArrayInputStream(zip.getBody()))) {
            java.util.zip.ZipEntry e;
            while ((e = in.getNextEntry()) != null) files.put(e.getName(), in.readAllBytes());
        }
        assertThat(files.keySet()).anyMatch(n -> n.startsWith("documents/") && n.endsWith("_cbc_report.pdf"));
        byte[] exported = files.entrySet().stream().filter(x -> x.getKey().startsWith("documents/"))
                .findFirst().orElseThrow().getValue();
        assertThat(exported).isEqualTo(pdf);
        assertThat(new String(files.get("README.txt"), java.nio.charset.StandardCharsets.UTF_8))
                .contains("could not be read").contains("cbc report.pdf");
    }

    @Test
    void registerPatient_missingDateOfBirth_returns400() {
        String body = "{\"name\":\"No DOB\",\"gender\":\"MALE\",\"phone\":\"9900112233\"}";
        ResponseEntity<String> res = rest.exchange("/hospital/patients", HttpMethod.POST,
                new HttpEntity<>(body, auth()), String.class);

        assertThat(res.getStatusCode()).isEqualTo(HttpStatus.BAD_REQUEST);
    }

    @Test
    void listPatients_isPaginatedAndScopedToHospital() {
        // register two, then list
        for (String n : new String[] {"Pat One", "Pat Two"}) {
            rest.exchange("/hospital/patients", HttpMethod.POST, new HttpEntity<>(
                    "{\"name\":\"" + n + "\",\"dateOfBirth\":\"1990-01-01\",\"gender\":\"MALE\",\"phone\":\"9900000000\",\"privacyConsent\":{\"status\":\"GIVEN\",\"givenBy\":\"PATIENT\",\"language\":\"EN\"}}",
                    auth()), String.class);
        }
        ResponseEntity<String> res = rest.exchange("/hospital/patients?page=0&size=10", HttpMethod.GET,
                new HttpEntity<>(auth()), String.class);

        assertThat(res.getStatusCode()).isEqualTo(HttpStatus.OK);
        assertThat(res.getBody()).contains("\"totalElements\"").contains("Pat One");
    }

    @Test
    void patientsEndpoint_withoutToken_isUnauthorized() {
        ResponseEntity<String> res = rest.getForEntity("/hospital/patients", String.class);
        assertThat(res.getStatusCode()).isIn(HttpStatus.UNAUTHORIZED, HttpStatus.FORBIDDEN);
    }
}
