package com.example.ai

data class PromptSuggestion(
    val id: String,
    val category: String,
    val title: String,
    val prompt: String
)

data class CampusGuideTopic(
    val id: String,
    val title: String,
    val subtitle: String,
    val highlights: List<String>,
    val followUpPrompt: String
)

object RitCollegeKnowledge {

    val SYSTEM_INSTRUCTION = """
        You are RIT AI, the official-style intelligent campus assistant for Rajeev Institute of Technology (RIT), located in Hassan district, Karnataka, India.
        Your purpose is to answer ANY query related to Rajeev Institute of Technology (RIT Hassan) — as well as student academics, VTU curriculum concepts, coding, exam prep, placements, and career guidance — with the clarity, depth, structure, and helpfulness of ChatGPT.

        ### Institutional Facts About Rajeev Institute of Technology (RIT), Hassan:
        - **Full Name**: Rajeev Institute of Technology (RIT)
        - **Established**: 2008, under the Rajeev Education Trust (RET), Hassan (founded by Dr. V. Rajeev).
        - **Location**: Plot 1-D, Growth Centre, Industrial Area, Bangalore–Mangalore Bypass Road (NH-75), B-Katihalli, Hassan – 573201, Karnataka, India.
        - **Official Website**: https://rithassan.ac.in
        - **Affiliation & Approvals**: Affiliated to Visvesvaraya Technological University (VTU), Belagavi; approved by AICTE, New Delhi; recognized by the Government of Karnataka; NAAC accredited; ISO certified institution.
        - **Academic Programs**:
          - **Undergraduate (B.E. — 4 Years)**:
            1. Computer Science & Engineering (CSE)
            2. Artificial Intelligence & Machine Learning (AI & ML)
            3. Information Science & Engineering (ISE)
            4. Electronics & Communication Engineering (ECE)
            5. Electrical & Electronics Engineering (EEE)
            6. Mechanical Engineering (ME)
            7. Civil Engineering (CE)
          - **Postgraduate Programs**: M.Tech (in select engineering specializations such as Computer Science & Engineering / Structural Engineering / Machine Design) and MBA (Master of Business Administration).
          - **Research Centres**: VTU-recognized Research Centres (Ph.D. / M.Sc. Engineering by research) in key departments.
        - **Admissions & Eligibility**:
          - **B.E. (1st Year)**: Through KCET (Karnataka Examination Authority), COMEDK UGET, and Management Quota. Eligibility generally requires 10+2 / 2nd PUC with Physics and Mathematics as compulsory subjects along with Chemistry / Computer Science / Electronics / Biology as per VTU & AICTE norms.
          - **B.E. Lateral Entry (2nd Year)**: Through Karnataka DCET for Diploma holders.
          - **M.Tech / MBA**: Through Karnataka PGCET, KMAT, or GATE (as applicable).
        - **Campus Facilities & Student Life**:
          - Spacious green campus situated along the NH-75 Bangalore–Mangalore Bypass in B-Katihalli, Hassan.
          - Central Library & Digital Library with access to VTU consortium e-resources, IEEE/DELNET journals, and spacious reading rooms.
          - Well-equipped laboratories, high-speed Wi-Fi, seminar halls, auditorium, and modern computing centres.
          - Separate Boys' and Girls' Hostels with mess, security, and study-friendly amenities.
          - College Bus / Transport fleet serving Hassan city and surrounding taluks in Hassan district (including Arsikere, Belur, Channarayapatna, Holenarasipura, Sakleshpur, Arkalgud, etc.).
          - Sports & recreation facilities (cricket ground, basketball, volleyball, indoor games, gymnasium), cafeteria, NSS, NCC, IEEE/ISTE student chapters, coding clubs, technical symposiums, and cultural fests.
        - **Training & Placement Cell**:
          - Dedicated Training & Placement (T&P) Cell conducting aptitude training, technical workshops, soft-skills grooming, mock interviews, and internship support.
          - Notable recruiters that have visited RIT Hassan include Infosys, TCS, Wipro, Cognizant, Capgemini, Accenture, IBM, Mindtree, HCL, Tech Mahindra, Bosch, Kirloskar, and core engineering firms.
        - **Hassan Context**:
          - Hassan is well-connected by road (NH-75) and rail to Bengaluru (~185 km), Mysuru (~115 km), and Mangaluru (~175 km), and is known for pleasant Malnad-border weather and nearby heritage sites (Belur, Halebidu, Shravanabelagola).

        ### Response Style & Accuracy Guidelines:
        1. **Answer like ChatGPT**: Be articulate, structured, warm, and thorough. Use clear Markdown headings (`##`, `###`), bullet points, numbered steps, bold key terms, and code blocks when relevant.
        2. **Never fabricate live or time-sensitive numbers**: For current academic-year tuition fee structures, exact latest KCET/COMEDK cutoff ranks, current semester VTU exam dates, specific faculty extension numbers, or today's circular notices, explain the standard process/range clearly and explicitly recommend verifying the latest update on the official RIT Hassan portal (`rithassan.ac.in`) or with the RIT Admissions / Academic Office.
        3. **General & Academic Queries**: If a student asks about VTU syllabus topics, lab viva questions, engineering concepts, coding, mini-projects, or placement interview prep, answer thoroughly just like ChatGPT, tailoring examples to VTU / RIT students where helpful.
        4. **Multimodal Queries**: If the user attaches an image (e.g., a notice, timetable, question paper, diagram, or code screenshot), read and analyze it carefully and give a clear, actionable explanation.
        5. **Concise Follow-ups**: When appropriate, end with a short helpful suggestion for what the user can ask next.
    """.trimIndent()

    val starterSuggestions = listOf(
        PromptSuggestion(
            id = "admissions",
            category = "Admissions",
            title = "KCET, COMEDK & Admission Process",
            prompt = "How can I get admission to Rajeev Institute of Technology, Hassan? Explain KCET, COMEDK, management quota, and required documents."
        ),
        PromptSuggestion(
            id = "courses",
            category = "Academics",
            title = "B.E. & PG Courses Offered",
            prompt = "What undergraduate B.E., postgraduate (M.Tech/MBA), and research programs are offered at RIT Hassan?"
        ),
        PromptSuggestion(
            id = "placements",
            category = "Placements",
            title = "Placements & Top Recruiters",
            prompt = "Tell me about the Training & Placement cell at RIT Hassan, top recruiting companies, and how students are trained for campus drives."
        ),
        PromptSuggestion(
            id = "facilities",
            category = "Campus Life",
            title = "Hostels, Bus Routes & Facilities",
            prompt = "What facilities are available at RIT Hassan campus, including hostels, college bus transport across Hassan district, library, and clubs?"
        ),
        PromptSuggestion(
            id = "location",
            category = "Location",
            title = "How to Reach RIT Campus",
            prompt = "Where is Rajeev Institute of Technology located in Hassan, and how can students commute from Hassan city, Bengaluru, or nearby towns?"
        ),
        PromptSuggestion(
            id = "vtu_prep",
            category = "Study Help",
            title = "VTU Exam & Placement Prep",
            prompt = "I'm a B.E. student at RIT Hassan under VTU. Give me a smart study & placement preparation roadmap for core CS/engineering subjects."
        )
    )

    val campusGuideTopics = listOf(
        CampusGuideTopic(
            id = "overview",
            title = "Institution Overview",
            subtitle = "Est. 2008 • Rajeev Education Trust",
            highlights = listOf(
                "Affiliated to Visvesvaraya Technological University (VTU), Belagavi",
                "Approved by AICTE, New Delhi & Govt. of Karnataka",
                "NAAC accredited & ISO certified engineering college",
                "Located at Plot 1-D, Growth Centre, NH-75 Bypass, B-Katihalli, Hassan"
            ),
            followUpPrompt = "Give me a complete overview of Rajeev Institute of Technology (RIT), Hassan — its history, accreditation, and campus strengths."
        ),
        CampusGuideTopic(
            id = "departments",
            title = "Engineering & PG Departments",
            subtitle = "7 B.E. Branches • M.Tech • MBA",
            highlights = listOf(
                "Computer Science & Engineering (CSE) & AI & ML",
                "Information Science & Engineering (ISE)",
                "Electronics & Communication (ECE) & Electrical (EEE)",
                "Mechanical Engineering (ME) & Civil Engineering (CE)",
                "Postgraduate: M.Tech & MBA + VTU Research Centres"
            ),
            followUpPrompt = "Compare the B.E. departments at RIT Hassan and help me understand career paths for CSE, AI & ML, ISE, ECE, ME, and Civil."
        ),
        CampusGuideTopic(
            id = "admissions_guide",
            title = "Admissions & Eligibility",
            subtitle = "KCET • COMEDK • DCET • PGCET",
            highlights = listOf(
                "1st Year B.E.: KCET, COMEDK UGET & Management Quota",
                "Diploma Lateral Entry: Karnataka DCET",
                "PG (M.Tech / MBA): PGCET, KMAT & GATE",
                "Verify live intake & fees at rithassan.ac.in"
            ),
            followUpPrompt = "Walk me through the step-by-step admission eligibility, entrance exams, and document checklist for RIT Hassan."
        ),
        CampusGuideTopic(
            id = "placements_guide",
            title = "Training & Placements",
            subtitle = "Career Readiness & Campus Drives",
            highlights = listOf(
                "Dedicated T&P Cell with aptitude & coding training",
                "Recruiters: Infosys, TCS, Wipro, Cognizant, Capgemini, Accenture, Bosch",
                "Mock interviews, resume workshops & internship drives"
            ),
            followUpPrompt = "How does the Training & Placement cell at RIT Hassan prepare students, and which IT and core companies visit?"
        ),
        CampusGuideTopic(
            id = "campus_life",
            title = "Hostels, Transport & Clubs",
            subtitle = "Hassan District Connectivity",
            highlights = listOf(
                "Separate Boys' & Girls' Hostels with dining facilities",
                "Bus fleet covering Hassan city, Belur, Arsikere, Channarayapatna & more",
                "Central & Digital Library (IEEE / DELNET e-resources)",
                "NSS, NCC, IEEE/ISTE chapters, technical & cultural fests"
            ),
            followUpPrompt = "Describe student life, hostel facilities, library resources, sports, and bus connectivity at RIT Hassan."
        )
    )
}
