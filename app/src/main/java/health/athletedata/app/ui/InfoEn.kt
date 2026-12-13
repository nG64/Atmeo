package health.athletedata.app.ui

/** Englische Fassung der Erklärtexte (Titel to Text). */
object InfoEn {
    val map: Map<Info, Pair<String, String>> = mapOf(
        Info.SLEEP_SCORE to ("Sleep score" to
            "The rating of your night from 0 to 100, calculated by your device (e.g. Garmin). It sums up duration, deep and REM sleep, interruptions and stress during the night.\n\n80–100: restful · 60–79: okay · below 60: rather poor."),
        Info.READINESS to ("Readiness" to
            "athletedata's answer to the question: how hard can you train today?\n\nIt starts from your recovery and deducts points if your training load has been very high recently.\n\n90+: train hard · 57–89: normal · 50–56: easy · below 50: prioritise recovery.\n\nImportant: the scale is tailored to you – around 65 is your normal, not “half fit”."),
        Info.RECOVERY to ("Recovery" to
            "How well your body has recovered – from body signals only: HRV and resting heart rate compared with your 60-day average, plus sleep and sleep debt. Recent training is not included here; readiness adds that."),
        Info.INFLUENCES to ("What affects your recovery" to
            "How many points (pts) each factor contributes to your recovery. Green bars raise it, red bars pull it down. The numbers on the right are points, not hours – the actual measurement is shown in small print under the name.\n\nExample: an HRV clearly above your average adds points, a high sleep debt costs points."),
        Info.RECOMMENDATION to ("Recommendation" to
            "athletedata's daily recommendation based on HRV, resting heart rate and sleep. It tells you whether you can do your plan as written or should rather scale back.\n\nHow you feel matters more than the number – it is a guide."),
        Info.FITNESS to ("Fitness (CTL)" to
            "Your average training over roughly the last 6 weeks. It rises slowly when you train regularly and falls slowly during breaks – the size of your “engine”, so to speak.\n\nThe number has no maximum and can only be compared with your own values."),
        Info.FATIGUE to ("Fatigue (ATL)" to
            "Your average training over roughly the last 7 days. It reacts quickly: it rises sharply after hard days and drops quickly after easy ones."),
        Info.FORM to ("Form (TSB)" to
            "Form = fitness − fatigue. It shows how fresh or tired you are right now.\n\nabove +25: very fresh (losing fitness over time)\n+5 to +25: fresh, ideal for racing\n−10 to +5: neutral\n−30 to −10: productive training zone\nbelow −30: high load, risk of overreaching\n\nThe orb shows your form at the start of the day – today's training is not included yet."),
        Info.PMC to ("Training status" to
            "Fitness, fatigue and form together describe your training status.\n\n“Ramp” is how much your fitness rises per week. Up to about +5 per week is considered well tolerated; much more raises the risk of injury.\n\n“Fitness compared to the year” shows where you are today between your lowest and highest value of the last 12 months."),
        Info.ZONES to ("Your zones today" to
            "Your heart rate and power ranges for today. If you are well recovered they are shifted up slightly (max. 5 %), if you are tired a little down.\n\nZ1 recovery · Z2 endurance · Z3 tempo · Z4 threshold · Z5+ hard.\nIf your planned session has its own targets, those apply."),
        Info.LOAD to ("Load" to
            "How demanding a session was for your body, similar to TSS in TrainingPeaks. It depends on duration and intensity: one hour right at your threshold gives about 100.\n\nFitness, fatigue and form are calculated from this load. Garmin uses a different scale (training load) – both are correct."),
        Info.SESSIONS to ("Sessions today" to
            "All sessions recorded today from your connected apps (e.g. Garmin, Rouvy, Hevy); duplicate recordings are merged. Tap to open the details.\n\n“✓ Plan” marks the session that belongs to your training plan."),
        Info.SEASON to ("Goal race" to
            "Fitness: your current value.\nTarget today: where you should be today according to the target curve.\nGoal: the fitness you want to reach by race day.\n\nThe target curve rises evenly from the start of the season to the goal at the end of the peak phase. Being a few points below is normal, e.g. after recovery weeks."),
        Info.ARC to ("Training arc" to
            "Solid line: your actual fitness.\nDashed: the target curve up to the race.\nGreen line: your goal.\nBars: load per week – white done, grey planned.\nColoured areas: training phases."),
        Info.PHASES to ("Training phases" to
            "Base: lots of easy training to build the engine.\nBuild: more race-like, intense sessions.\nPeak: highest load, race-specific.\nTaper: less volume so you get fresh.\nRace week: just short activations."),
        Info.ON_TRACK to ("On track?" to
            "Needed: how much your fitness has to rise per week from now on to reach the goal in time.\nRecently: how much it actually rose over the last 4 weeks.\nGap: how far you are currently above (+) or below (−) the target curve."),
        Info.STAGES to ("Sleep stages" to
            "Deep sleep: physical recovery, muscle repair.\nLight sleep: the largest share, transition between stages.\nREM: dream sleep, important for the mind and learning.\nAwake: short wake phases are completely normal.\n\nTypical: 15–25 % deep, 20–25 % REM."),
        Info.HYPNOGRAM to ("Sleep timeline" to
            "Shows which stage you were in during the night. 4–6 cycles per night are normal: deep sleep mainly in the first half of the night, REM phases get longer towards the morning."),
        Info.SLEEP_RATING to ("Rating" to
            "Your device's assessment of the individual parts of your night – from “Poor” through “Fair” and “Good” to “Excellent”."),
        Info.HR_ZONES to ("Heart rate zones" to
            "How much time you spent in each heart rate range.\n\nZone 1 recovery · Zone 2 endurance · Zone 3 tempo · Zone 4 threshold · Zone 5 maximal.\n\nFor long races, lots of time in zones 1–2 matters most."),
        Info.POWER_ZONES to ("Power zones" to
            "How much time you rode in each power range, calculated from your FTP.\n\nZone 2 is your endurance range, zone 4 is around threshold, from zone 5 it gets really hard."),
        Info.BEST_POWER to ("Best power" to
            "Your highest average power over different time spans in this session – e.g. the strongest 5 minutes. You only see personal bests when compared with all rides."),
        Info.ACTIVITY_METRICS to ("Key figures" to
            "NP (normalised power): watts that reflect the load better than the average, because hard sections count more.\n\nIntensity (IF): NP divided by your FTP. 0.75 is easy, 0.85–0.95 brisk, 1.0 equals one hour flat out.\n\nLoad: see ⓘ at “Sessions today”."),
        Info.WIND to ("Wind" to
            "Where the wind came from relative to your direction of travel, as a share of the route – calculated from local wind data and your GPS direction. Headwind = within 60° from the front, tailwind = within 60° from behind."),
        Info.DISCIPLINES to ("Sports" to
            "Per sport in the selected period: volume per week, your longest training day and the total.\n\n“Longest day” adds up all sessions of a day – two commutes on one day count as one day.\n\nIf you have a goal race, you also see how close your longest day already is to the race distance. For running a shorter guide value applies, because you usually don't run the full race distance in training.\n\nTap to see all sessions of this sport."),
        Info.BEST_PACE to ("Best pace" to
            "Your fastest average pace over different time spans when running – even if the section was part of a longer run. A slow value doesn't mean you can't go faster, only that you didn't in this period."),
        Info.STRENGTH to ("Strength" to
            "From your Hevy workouts. For each exercise the best working set of every session is taken, and an estimated one-rep max (1RM) is calculated from it. If it rises, you are getting stronger – even if you do more reps instead of more weight.\n\nExercises without weight (e.g. with a band) show the most reps. Warm-up sets don't count."),
        Info.BODY to ("Body" to
            "Weekly averages of the last 13 weeks. Weight only comes from a connected scale, not from profile entries. A falling resting heart rate and a rising HRV over weeks are typical signs of growing endurance fitness."),
        Info.ROUTES to ("Routes" to
            "Rides and runs with the same name and similar length (±10 %) are recognised as one route – e.g. your commute. That way you can see directly whether you are getting faster or more efficient on the same route. Wind and traffic lights affect the speed too, of course."),
        Info.EFFICIENCY to ("Efficiency" to
            "Average power divided by average heart rate. If you push more watts at the same heart rate, the value rises – a good sign of growing aerobic endurance, largely independent of the wind."),
        Info.SLEEP_DEBT to ("Sleep debt" to
            "How much sleep you have been missing compared with your personal sleep need over the last few days – calculated by your device (e.g. Garmin).\n\nShort nights build up sleep debt, longer nights and naps reduce it again. The value applies to the morning after each night.\n\nbelow 1 h: hardly any catching up · 1–3 h: some · over 3 h: clear – then recovery and performance noticeably suffer.\n\nThe chart shows each night individually: how much more (above zero, green) or less (below zero, yellow) you slept than your personal sleep need. It turns red when more than 1.5 hours were missing."),
        Info.POOL to ("Swim times" to
            "When you can swim at the pool. The app uses this for planned swim sessions: it shows the opening hours, warns you if the pool is closed that day and finds a slot on “Today” that fits your appointments.\n\nTimes change? Just adjust them here – they are only stored on your phone."),
        Info.FUELING to ("Fueling" to
            "Guide values for long sessions based on common sports-science recommendations: up to 2 hours 30–60 g carbs per hour, beyond that 60–90 g (a bit less when running, because the stomach gets shaken more). Plus 500–750 ml fluid per hour, more indoors.\n\nYou can enter your own products (e.g. carb powder or electrolyte tablets) in the settings under “My fueling”. Test new amounts in training, not on race day – your stomach needs to get used to them."),
        Info.DAY_CHECK to ("Your day" to
            "Today's appointments from your Google Calendar (athletedata's plan entries don't count as appointments). From these the app calculates free time slots between 6:00 and 21:30 – and for swim sessions, which pool slot still fits (including 10 minutes to change)."),
        Info.PREDICTION to ("Run prediction" to
            "The time range athletedata expects for the run distance of your goal race – calculated for a fresh run from your threshold pace and your long runs. In a triathlon you run noticeably slower after the swim and bike.\n\nThe app remembers the middle of the range every day, so over the months you can see whether you are getting faster."),
        Info.TRI_ESTIMATE to ("Estimated finish time" to
            "atmeo's own estimate for the whole race – athletedata itself only provides a prediction for the run.\n\nSwim: your threshold pace in the water plus a margin for the distance.\nBike: a share of your FTP that depends on the race length, converted into speed using air resistance, rolling resistance, weight and the course elevation.\nRun: the run prediction plus a margin for fatigue after the bike.\nPlus the transition times.\n\nThe range is deliberately wide. Pacing, fueling, weather and how you feel on the day make a big difference. The app remembers the middle every day – so you can see the estimate drop as you train."),
        Info.RACE_FUEL to ("Race fueling" to
            "How much you should eat and drink during the race – calculated from your estimated finish time and your data.\n\nCarbs: the estimated bike power gives your energy use (watts × 3.6 ≈ kcal per hour). The closer to your FTP, the more of it comes from carbs. For the run the app uses about 1 kcal per kg and km. The recommendation is as much as you burn – at most what the stomach handles well (30, 60 or 90 g per hour depending on duration, at most 60 on the run).\n\nFluid: your sweat rate depends on effort and temperature. Sweat tests adapt it to you. The recommendation is to replace about three quarters of it on the bike and a little over half on the run.\n\nSodium: sweat rate × sodium in sweat (average 900 mg per litre, your own lab value in Settings).\n\nThese are guide values. Test the amounts in training – the gut can be trained, and on race day: nothing new."),
        Info.BEST_SWIM to ("Swim · best times" to
            "Your fastest times over 100 m to 1.5 km – calculated from the individual lengths your watch records in the pool.\n\nOnly freestyle lengths swum non-stop count. A rest, another stroke or an obvious watch error (e.g. a turn detected too early) breaks the distance. Within a longer block the fastest section counts too – so your best 400 m can sit in the middle of a 1000.\n\n“Non-stop” is the longest distance without a rest, “Threshold” the swim threshold stored in athletedata."),
        Info.CSS to ("CSS (Critical Swim Speed)" to
            "An estimate of your threshold pace in the water: (400 m time − 200 m time) ÷ 2, here from your best times.\n\nIt is most accurate when both times come from a real test (full 400 m and 200 m with a rest in between). From training lengths it is a guide – if it is clearly below your threshold in athletedata, a CSS test is worth doing."),
        Info.BEDTIME to ("Bedtime" to
            "When to go to bed tonight so you get enough sleep before your first commitment tomorrow.\n\nThe app looks at your calendar (appointments and sessions with a time) and – for swim sessions – at the first pool window in the morning. Before the first one it allows 60 minutes to get up, have breakfast and get there. If nothing early is on, your usual wake-up time from Settings applies.\n\nSleep duration: your sleep need (from your watch, otherwise 8 h) plus a quarter of your sleep debt, at most 45 minutes extra – sleep can only be caught up in stages. Plus 15 minutes to fall asleep.\n\nOptionally a notification comes about 45 minutes before."),
        Info.NOTES to ("How you feel" to
            "Note down when something niggles, or you are ill or feeling flat – with a severity from 1 (barely noticeable) to 5 (severe). Tap the topic later to record how you feel today until it is “fine again”.\n\nThere is one entry per topic and day. Saving again on the same day updates today’s entry. The bars show the last few days: tall and orange means severe, flat and green means fine.\n\nEntries stay on your phone. With “Send to the coach” on, the entry is also saved as a coaching note in athletedata – in your own words – but only when the severity or text changed, so the coach plan can take it into account, e.g. by planning runs more gently.\n\nOpen topics from the last three weeks are shown on “Today”. “Fine again” stays visible until the end of the day."),
        Info.SPORT_SPLIT to ("Split" to
            "How your training time in the selected period is split between swimming, cycling and running – strength and other sports are not counted here.\n\nThe light areas are common guide values. For middle and long distance: swim 15–20 %, bike 50–58 %, run 25–30 %. For sprint and Olympic: swim 20–25 %, bike 40–50 %, run 30–35 %. Which apply depends on your goal race.\n\nShort deviations are normal, e.g. during a bike block. If a discipline stays clearly below for weeks, the app points it out. With an injury this can be deliberate."),
        Info.HEAT to ("Heat preparation" to
            "For a summer race it helps if your body is used to the heat: it sweats earlier and more, loses less salt and your heart rate stays lower.\n\nAbout 10 sessions in the heat in the weeks before the race are enough, each 45–90 minutes easy to moderate. The effect lasts about 2–3 weeks.\n\nThe app automatically counts sessions of 30 minutes or more on days with at least 24 °C where you live, and optionally indoor sessions. You can log a sauna after training (20–30 min) yourself.\n\nThe card appears from 10 weeks before a race between May and September."),
        Info.STRENGTH_NEXT to ("Next time" to
            "Suggestions from your recent strength sessions in Hevy.\n\n+ weight: you completed all sets at the top weight cleanly twice in a row (at most one rep fewer than in the first set). From 20 kg atmeo suggests 2.5 kg more, below that 1 kg.\n+1 rep: done cleanly once – consolidate the reps first.\nHold: clearly fewer reps in the last sets than in the first.\n\nBodyweight exercises progress by reps. The suggestions are a guide – technique comes first."),
        Info.POWER_WEIGHT to ("Weight & watts per kg" to
            "Your weight from the scale (e.g. Withings) as a weekly average and your power per kilogram: FTP ÷ current weight.\n\nWatts per kg matter on climbs and into headwind – they rise when FTP grows or weight drops.\n\nThe target weight is optional and only shown as a green band. Health and energy for training come first."),
        Info.INSIGHTS to ("What your data shows" to
            "atmeo compares your days over the last 12 months, for example: how high is your HRV the morning after a hard training day compared with normal days? And how ready are you after nights under 7 hours?\n\nA pattern is only shown if both groups have at least 8 days and the difference is noticeable.\n\nThese are observations, not proof: a hard day often coincides with little sleep too. As a hint of what to watch, they are very personal though."),
        Info.RACE_REPORT to ("Race report" to
            "After a race atmeo looks for the sessions on race day – swim, bike and run, plus transitions for a multisport recording – and compares them with your estimated finish time.\n\nThe share button creates a story card with total time and splits.\n\nThe report stays at the top of the season for 30 days."),
        Info.RACE_RECOVERY to ("Recovery after the race" to
            "In the 14 days after a race atmeo shows how HRV, resting HR and sleep recover – each against your normal of the last 60 days.\n\nThe expected duration roughly follows the distance: sprint about 2 days, Olympic 4, middle 7, long distance around 14.\n\n“Ready again” means: on two days in a row HRV at most 3 ms below and resting HR at most 2 beats above your normal."),
        Info.NUTRITION to ("Nutrition" to
            "How much you burn and have eaten today.\n\nBurn = resting energy + training + everyday activity. Resting energy comes from your watch's last complete day. Training is the active calories of your sessions. Everyday is the rest of your movement. Today's burn keeps counting until midnight.\n\nMeals come from your athletedata food log: from a connected nutrition app, the WhatsApp coach or directly from atmeo.\n\nIf you have set your own targets in athletedata, they apply. Otherwise atmeo uses guide values: protein 1.6 g per kg (1.8 on strength and long days), carbs 3–7 g per kg depending on training time, fat the rest, at least 1 g per kg.\n\nAll values are estimates from your devices and apps."),
        Info.SWAP to ("Swap session" to
            "If today's planned session doesn't fit, atmeo suggests two easier alternatives: the same sport shorter and easy (zone 2) and a gentler other activity.\n\nThe suggestion appears by itself when athletedata recommends “reduce” or “rest” and a demanding session is planned today (intervals, high zone or very long).\n\nThe chosen session goes to your watch and the old one is removed there. Your athletedata plan stays as it is."),
        Info.HYDRATION to ("Drinks" to
            "Your drinking goal for today: a base of 35 ml per kg body weight (2.5 l without a weight), plus sweat loss in training – sessions done and still planned.\n\nPer hour of training atmeo assumes about 0.6 l of sweat, more when it's warm. If you have entered sweat tests, your personal value applies. You replace about 80 % of it.\n\nTap an amount to log it, “Undo” removes the last entry. Long-press your own sizes to delete them.\n\nEntries stay only on your phone. Food contains water too – the goal is a guide, not a must."),
        Info.NUTRITION_TREND to ("Nutrition trend" to
            "Weekly averages from your food log against your burn.\n\nEaten only counts days with entries, burn (resting + active calories from your watch) only complete days. Weeks with fewer than three logged days are faded – usually something is missing from the log.\n\nThe line shows your weight. If balance and weight don't match over weeks, it is often missing entries or the watch's calorie estimate.\n\nGuide values for endurance sport: protein 1.6–2.0 g per kg, carbs 5–7 g per kg (more on long days)."),
        Info.INFECTION to ("Signs of an infection" to
            "The card appears when athletedata itself reports an illness signal or at least two values clearly differ from your 60-day normal: resting HR at least 5 beats higher, HRV at least 8 ms lower or breathing rate clearly raised.\n\nSuch patterns often show 1–2 days before you feel an infection. They can also come from alcohol, short sleep, stress or a very hard session.\n\nNot a diagnosis – with fever or symptoms see a doctor. Training with fever is dangerous."),
        Info.SLEEP_REGULARITY to ("Sleep regularity" to
            "How much your bed and wake-up times varied over the last 14 nights – as the average deviation from your typical time.\n\nUp to about 30 minutes counts as regular. Regular times are closely linked to better HRV, recovery and performance, often more than a single long night.\n\nYellow bars are the nights before Saturday and Sunday. If the weekend shifts a lot, Monday gets harder (“social jet lag”)."),
        Info.ALL_RACES to ("All races" to
            "All upcoming races from your goals in athletedata, by date – including those after your goal race.\n\nA is your main race, B and C are preparation or fun races. It doesn't have to be a triathlon: running, cycling and swimming races work just the same.\n\nTap the distance to choose or change it. It stays on your phone only and is used for the estimated finish time and the recovery after the race.\n\nYou add new races in athletedata, e.g. in the chat with your coach."),
        Info.PREP_RACE to ("Preparation races" to
            "Other races before your main race, as you entered them in athletedata (B or C priority). They also appear as a yellow marker in the training arc.\n\nA preparation race is ideal for testing transitions, fueling and pacing under race conditions."),
        Info.MILESTONES to ("Milestones" to
            "Small achievements the app detects automatically:\n\n⏳ Countdown marks to your goal race (e.g. 100 days to go)\n⚡ Power values from the last 90 days that are as good as the best of the whole year\n🏅 Your longest ride, run or swim of the last 4 weeks – if it was this week\n🎯 When you completed at least 90 % of your plan over the last 4 weeks\n\nYou also get new milestones as a notification."),
        Info.RATING to ("How was it?" to
            "Your own assessment of the session. Effort (RPE): 1–3 easy, 4–6 medium, 7–8 hard, 9–10 maximal. Plus how you felt afterwards.\n\nThe rating is saved to athletedata. Your athletedata coach reads it, and it feeds into the assessment of your readiness."),
        Info.WARNING to ("Early warning" to
            "Only appears if your HRV is clearly below or your resting heart rate clearly above your 60-day normal range (or the sleep score clearly below it) – within the last two days.\n\nThis is often the first sign of an infection or too much load, sometimes just alcohol, heat or a short night. How you feel matters more than the number."),
        Info.WEATHER to ("Commute weather" to
            "The forecast for your commutes: morning (5–9) and afternoon (15–19). Before 9:00 you see today, after that tomorrow.\n\nThe location comes from your athletedata profile. “Feels like” takes wind and humidity into account – on the bike it often feels even colder because of the headwind from riding."),
        Info.PLAN to ("Training plan" to
            "How many of your planned sessions you completed in the period. From about 85 % the plan counts as followed.\n\nKey sessions are the most important sessions of the week."),
        Info.INTENSITY to ("Easy vs. hard" to
            "How the time of your bike, run and swim sessions splits across heart rate zones: easy (zones 1–2), moderate (zone 3) and hard (zone 4 and up).\n\nMany endurance athletes follow the 80/20 rule: about 80 % easy, 20 % moderate to hard. Too much time in the middle is tiring without giving as much as truly hard sessions.\n\nOnly sessions with heart rate count. If fewer than half the sessions have HR zones, atmeo shows only the measured weeks and no overall verdict. Strength and other activities don't count."),
        Info.LOAD_BALANCE to ("Load balance" to
            "Acute : chronic compares the load of the last 7 days with the average of the last 4 weeks. 0.8–1.3 is the usual sweet spot. Well above it, load is rising faster than your body is used to; below it, you're recovering or training less.\n\nMonotony shows how similar the days of a week are. From 2 up, the variation between easy and hard days is missing.\n\nAll sports are combined. The split shows which sports the load comes from."),
        Info.EF_TREND to ("Efficiency trend" to
            "How much output you produce per heartbeat: on the bike watts divided by heart rate, running speed (metres per minute) divided by heart rate. If it rises, you go faster or stronger at the same heart rate.\n\nThe steady sessions of the first and the last 4 weeks are compared; races, intervals and long stops are left out.\n\nThe value also moves with weather, terrain, fatigue and how easy you went. Bike and run use different units and can't be compared."),
        Info.GOAL_CHECK to ("Goal check" to
            "Enter your current value, your goal and the time until then. atmeo works out how much improvement per week is needed and compares it with typical rates for trained amateur athletes.\n\nFTP: about 1–2 % per week in a focused build block. Running times: about 0.25–0.5 % per week.\n\nYour athletedata numbers are added: training hours over the last 4 weeks, fitness (CTL) and what you've already shown. Beginners often improve faster, very experienced athletes slower."),
        Info.RACE_RESULT to ("Official result" to
            "Looks up your official result in the results databases: finish time, splits and placing.\n\nAvailable for IRONMAN and IRONMAN 70.3, HYROX and the Berlin, Boston, Chicago, London and New York marathons. Other races have no database behind them.\n\nEnter your name as it appears in the results. The name is only used for the search and is stored on the device."),
    )
}
