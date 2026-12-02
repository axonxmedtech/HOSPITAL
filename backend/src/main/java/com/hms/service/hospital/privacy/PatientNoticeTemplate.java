package com.hms.service.hospital.privacy;

/**
 * The starting text of a facility's patient privacy notice (DPDP Act s.5, DPDP Rules r.3: the
 * personal data, the purposes, how to withdraw consent, exercise rights and complain). Filled
 * with the facility's name, address and grievance officer, then edited and published by the
 * facility admin. DRAFT wording: to be reviewed by counsel; the Hindi and Marathi versions by a
 * native speaker as well.
 */
public final class PatientNoticeTemplate {

    private PatientNoticeTemplate() {
    }

    static final String EN = """
            PRIVACY NOTICE FOR PATIENTS
            {{FACILITY}}
            {{ADDRESS}}

            We collect and use your personal data to treat you and to run your care with us. This notice \
            explains what we collect, why, and your rights under the Digital Personal Data Protection \
            Act, 2023.

            1. What we collect
            - Your name, age / date of birth, gender, phone number, email and address.
            - Your health information: history, symptoms, examinations, diagnoses, test results, \
            prescriptions, treatment, admission and surgery records, and documents you give us.
            - Billing, payment and insurance details.
            - If you are a child, or someone acts for you, the name and relationship of your guardian.

            2. Why we use it
            - To diagnose and treat you, and to coordinate your care among our doctors, nurses, \
            laboratory and pharmacy.
            - To prepare prescriptions, reports, bills, discharge summaries and appointment follow-ups.
            - To process insurance claims you ask us to make.
            - To keep the medical records the law requires and to meet our legal duties.

            3. Who sees it
            Only our staff who need it for your care or billing. Our software provider stores it \
            securely for us under a written contract and may not use it for anything else. We share it \
            with others (for example your insurer or another hospital) only when you ask, or when the \
            law requires. Every time a staff member opens your record it is logged.

            4. How long we keep it
            For as long as the law requires us to keep medical records, and then we delete it.

            5. Your choices and rights
            - You may withdraw your consent at any time by telling us. This will not affect care \
            already given. Records the law requires us to keep will be kept.
            - You may ask for a summary of your data, ask us to correct or update it, ask us to erase \
            data we no longer need to keep, and nominate a person to act for you.
            - In an emergency we may treat you and use your data before you can consent.

            6. Questions and complaints
            {{GRIEVANCE}}
            If you are not satisfied with our reply, you may complain to the Data Protection Board \
            of India.
            """;

    static final String HI = """
            मरीज़ों के लिए गोपनीयता सूचना
            {{FACILITY}}
            {{ADDRESS}}

            आपका इलाज करने और आपकी देखभाल की व्यवस्था करने के लिए हम आपका व्यक्तिगत डेटा एकत्र और \
            उपयोग करते हैं। यह सूचना बताती है कि हम क्या एकत्र करते हैं, क्यों करते हैं, और डिजिटल \
            व्यक्तिगत डेटा संरक्षण अधिनियम, 2023 के तहत आपके क्या अधिकार हैं।

            1. हम क्या एकत्र करते हैं
            - आपका नाम, आयु / जन्म तिथि, लिंग, फ़ोन नंबर, ईमेल और पता।
            - आपकी स्वास्थ्य जानकारी: इतिहास, लक्षण, जाँच, निदान, टेस्ट रिपोर्ट, दवाइयाँ, उपचार, \
            भर्ती और ऑपरेशन के रिकॉर्ड, और आपके द्वारा दिए गए दस्तावेज़।
            - बिल, भुगतान और बीमा की जानकारी।
            - यदि आप बच्चे हैं या कोई आपकी ओर से कार्य करता है, तो आपके अभिभावक का नाम और संबंध।

            2. हम इसका उपयोग क्यों करते हैं
            - आपका निदान और उपचार करने, और हमारे डॉक्टरों, नर्सों, प्रयोगशाला और फ़ार्मेसी के बीच \
            आपकी देखभाल का समन्वय करने के लिए।
            - पर्चे, रिपोर्ट, बिल, डिस्चार्ज सारांश और फ़ॉलो-अप अपॉइंटमेंट तैयार करने के लिए।
            - आपके कहने पर बीमा दावे करने के लिए।
            - क़ानून द्वारा आवश्यक चिकित्सा रिकॉर्ड रखने और अपने क़ानूनी दायित्व पूरे करने के लिए।

            3. इसे कौन देखता है
            केवल हमारे वे कर्मचारी जिन्हें आपकी देखभाल या बिलिंग के लिए इसकी आवश्यकता है। हमारा \
            सॉफ़्टवेयर प्रदाता लिखित अनुबंध के तहत इसे हमारे लिए सुरक्षित रखता है और इसका किसी अन्य \
            काम के लिए उपयोग नहीं कर सकता। हम इसे दूसरों (जैसे आपकी बीमा कंपनी या कोई अन्य अस्पताल) \
            के साथ केवल आपके कहने पर या क़ानून की आवश्यकता होने पर साझा करते हैं। जब भी कोई कर्मचारी \
            आपका रिकॉर्ड खोलता है, उसका लॉग रखा जाता है।

            4. हम इसे कितने समय तक रखते हैं
            जब तक क़ानून के अनुसार चिकित्सा रिकॉर्ड रखना आवश्यक है, उसके बाद हम इसे हटा देते हैं।

            5. आपके विकल्प और अधिकार
            - आप हमें बताकर किसी भी समय अपनी सहमति वापस ले सकते हैं। इससे पहले दी गई देखभाल पर कोई \
            प्रभाव नहीं पड़ेगा। क़ानून द्वारा आवश्यक रिकॉर्ड रखे जाएँगे।
            - आप अपने डेटा का सारांश माँग सकते हैं, उसे सुधारने या अद्यतन करने के लिए कह सकते हैं, \
            जिस डेटा को रखना अब आवश्यक नहीं है उसे हटाने के लिए कह सकते हैं, और अपनी ओर से कार्य \
            करने के लिए किसी व्यक्ति को नामित कर सकते हैं।
            - आपातकाल में हम आपकी सहमति से पहले आपका इलाज कर सकते हैं और आपके डेटा का उपयोग कर सकते हैं।

            6. प्रश्न और शिकायतें
            {{GRIEVANCE}}
            यदि आप हमारे उत्तर से संतुष्ट नहीं हैं, तो आप भारतीय डेटा संरक्षण बोर्ड में शिकायत कर \
            सकते हैं।
            """;

    static final String MR = """
            रुग्णांसाठी गोपनीयता सूचना
            {{FACILITY}}
            {{ADDRESS}}

            तुमच्यावर उपचार करण्यासाठी आणि तुमच्या काळजीची व्यवस्था करण्यासाठी आम्ही तुमचा वैयक्तिक \
            डेटा गोळा करतो आणि वापरतो. आम्ही काय गोळा करतो, का करतो आणि डिजिटल वैयक्तिक डेटा संरक्षण \
            अधिनियम, 2023 अंतर्गत तुमचे अधिकार काय आहेत, हे ही सूचना सांगते.

            1. आम्ही काय गोळा करतो
            - तुमचे नाव, वय / जन्मतारीख, लिंग, फोन नंबर, ईमेल आणि पत्ता.
            - तुमची आरोग्य माहिती: इतिहास, लक्षणे, तपासणी, निदान, चाचणी अहवाल, औषधे, उपचार, दाखल \
            व शस्त्रक्रियेचे रेकॉर्ड आणि तुम्ही दिलेली कागदपत्रे.
            - बिल, पेमेंट आणि विम्याची माहिती.
            - तुम्ही लहान मूल असल्यास किंवा कोणी तुमच्या वतीने काम करत असल्यास, तुमच्या पालकाचे नाव \
            आणि नाते.

            2. आम्ही ती का वापरतो
            - तुमचे निदान व उपचार करण्यासाठी आणि आमचे डॉक्टर, परिचारिका, प्रयोगशाळा व फार्मसी यांच्यात \
            तुमच्या काळजीचे समन्वय करण्यासाठी.
            - प्रिस्क्रिप्शन, अहवाल, बिले, डिस्चार्ज सारांश आणि फॉलो-अप भेटी तयार करण्यासाठी.
            - तुम्ही सांगितल्यास विमा दावे करण्यासाठी.
            - कायद्याने आवश्यक असलेले वैद्यकीय रेकॉर्ड ठेवण्यासाठी आणि आमची कायदेशीर कर्तव्ये पूर्ण \
            करण्यासाठी.

            3. ती कोण पाहते
            तुमच्या काळजीसाठी किंवा बिलिंगसाठी जिची गरज आहे असे आमचे कर्मचारीच. आमचा सॉफ्टवेअर पुरवठादार \
            लेखी कराराअंतर्गत ती आमच्यासाठी सुरक्षित ठेवतो आणि इतर कोणत्याही कामासाठी वापरू शकत नाही. \
            आम्ही ती इतरांना (उदा. तुमची विमा कंपनी किंवा दुसरे रुग्णालय) फक्त तुम्ही सांगितल्यास किंवा \
            कायद्याने आवश्यक असल्यास देतो. कर्मचारी तुमचा रेकॉर्ड उघडतात तेव्हा प्रत्येक वेळी त्याची नोंद \
            ठेवली जाते.

            4. आम्ही ती किती काळ ठेवतो
            कायद्यानुसार वैद्यकीय रेकॉर्ड ठेवणे आवश्यक आहे तोपर्यंत, त्यानंतर आम्ही ती हटवतो.

            5. तुमचे पर्याय आणि अधिकार
            - आम्हाला सांगून तुम्ही कधीही तुमची संमती मागे घेऊ शकता. आधी दिलेल्या उपचारांवर याचा परिणाम \
            होणार नाही. कायद्याने आवश्यक असलेले रेकॉर्ड ठेवले जातील.
            - तुम्ही तुमच्या डेटाचा सारांश मागू शकता, तो दुरुस्त किंवा अद्ययावत करण्यास सांगू शकता, जो \
            डेटा ठेवणे आता आवश्यक नाही तो हटवण्यास सांगू शकता आणि तुमच्या वतीने काम करण्यासाठी एखाद्या \
            व्यक्तीला नामनिर्देशित करू शकता.
            - आणीबाणीच्या वेळी तुमची संमती मिळण्यापूर्वी आम्ही तुमच्यावर उपचार करू शकतो आणि तुमचा डेटा \
            वापरू शकतो.

            6. प्रश्न आणि तक्रारी
            {{GRIEVANCE}}
            आमच्या उत्तराने तुमचे समाधान न झाल्यास तुम्ही भारतीय डेटा संरक्षण मंडळाकडे तक्रार करू शकता.
            """;

    private static final String GRIEVANCE_EN = "Contact our Grievance Officer: %s";
    private static final String GRIEVANCE_HI = "हमारे शिकायत अधिकारी से संपर्क करें: %s";
    private static final String GRIEVANCE_MR = "आमच्या तक्रार अधिकाऱ्याशी संपर्क साधा: %s";
    private static final String FALLBACK_EN = "the hospital administrator at the reception desk";
    private static final String FALLBACK_HI = "रिसेप्शन पर अस्पताल प्रशासक";
    private static final String FALLBACK_MR = "स्वागत कक्षातील रुग्णालय प्रशासक";

    /** Fills the template for one language. {@code grievanceContact} may be blank. */
    public static String fill(String language, String facility, String address, String grievanceContact) {
        String template;
        String grievance;
        String fallback;
        switch (language) {
            case "HI" -> { template = HI; grievance = GRIEVANCE_HI; fallback = FALLBACK_HI; }
            case "MR" -> { template = MR; grievance = GRIEVANCE_MR; fallback = FALLBACK_MR; }
            default -> { template = EN; grievance = GRIEVANCE_EN; fallback = FALLBACK_EN; }
        }
        String contact = grievanceContact == null || grievanceContact.isBlank() ? fallback : grievanceContact;
        return template
                .replace("{{FACILITY}}", facility == null ? "" : facility)
                .replace("{{ADDRESS}}", address == null ? "" : address)
                .replace("{{GRIEVANCE}}", String.format(grievance, contact))
                .strip();
    }
}
