import in.veyro.core.*;
import java.io.File;
import java.text.SimpleDateFormat;
import java.util.*;

/** The things people say all day, in English, Hinglish and Hindi. Each has to come out as exactly this, without any AI. "ai": it's left to the AI, and never guessed. */
public class EverydayTest {
    private static final String[] SAID = {
            // focus and blocking
            "i want to study = start_focus", "mujhe padhai karni hai = start_focus", "study with me for one hour = start_focus{minutes=60}", "kitna time bacha hai = focus_status", "kitne minute bache hai = focus_status",
            "instagram aur games block karo = block{name=instagram} block{name=games}", "instagram ko block kar do = block{name=instagram}", "instagram, youtube aur games block kar do = block{name=instagram} block{name=youtube} block{name=games}",
            "padhte time instagram block karna = block{name=instagram}", "jab main padh raha hu tab games band rakho = block{name=games}", "games band karo = block{name=games}", "instagram unblock karo = unblock{name=instagram}",
            "pause = media_control{action=play_pause, timer=true}", "continue = media_control{action=play_pause, timer=true}", "take a break = pause_focus", "break chahiye = pause_focus",
            "turn on productive mode = set_mode{mode=productivity}", "productive mode on karo = set_mode{mode=productivity}", "switch to creative mode = set_mode{mode=creative}", "stop productive mode = set_mode{mode=creative}",
            "raat 11 baje se subah 6 baje tak sab band karo = limits{what=sleep, on=true, from=23:00, to=06:00}", "11 se 6 tak phone band rakho = limits{what=sleep, on=true, from=23:00, to=06:00}",
            "reels ki limit 20 minutes karo = limits{what=reels_a_day, minutes=20}", "reels sirf 20 minute dekhne do = limits{what=reels_a_day, minutes=20}", "din me 30 minute reels = limits{what=reels_a_day, minutes=30}",
            "do not disturb on = do_not_disturb{on=true}", "turn off do not disturb = do_not_disturb{on=false}", "phone silent karo = do_not_disturb{on=true}", "silent mode off karo = do_not_disturb{on=false}", "dnd off = do_not_disturb{on=false}",
            // people
            "mummy ko call lagao = call{who=mummy}", "mummy ko phone lagao = call{who=mummy}", "mummy ko whatsapp call karo = call{who=mummy, app=whatsapp}", "usko call karo = ai", "call mummy = call{who=mummy}",
            "send hi to amritansh on whatsapp = send_text{who=amritansh, text=hi, app=whatsapp}", "whatsapp pe papa ko hi bhejo = send_text{who=papa, text=hi, app=whatsapp}", "papa ko i will be late bhej do whatsapp pe = send_text{who=papa, text=i will be late, app=whatsapp}",
            "amritansh ko whatsapp karo ki kal milte hain = send_text{who=amritansh, text=kal milte hain, app=whatsapp}", "papa ko 500 rupaye bhejo = ai", "send 500 rupees to rahul on whatsapp = ai", "rahul ko photo bhejo = ai",
            "open whatsapp and read all the unread chats and answer them one by one after my approval = answer_unread{app=whatsapp}", "read my unread messages = unread_messages", "whatsapp ke unread messages padho = unread_messages{app=whatsapp}", "reply to all unread chats = answer_unread",
            "sabke unread messages ka reply karo = answer_unread", "mere unread chats padho aur ek ek karke jawab do = answer_unread", "unread chats padh ke sunao aur mujhse puchkar reply karo = answer_unread", "check whatsapp = unread_messages{app=whatsapp}", "any new messages = unread_messages",
            "reply to papa's message = reply_chat{who=papa}", "reply to this = reply_chat", "iska reply karo = reply_chat", "papa ko reply karo ki main aa raha hu = reply_chat{who=papa, hint=main aa raha hu}", "rahul ke message ka jawab do = reply_chat{who=rahul}", "reply to rahul saying yes = reply_chat{who=rahul, hint=yes}", "reply to everyone = ai", "read papa's unread messages = ai",
            // time
            "subah 6 baje ka alarm lagao = set_alarm{at=06:00}", "kal subah 5 baje ka alarm laga do = set_alarm{at=05:00}", "mujhe subah sadhe 5 baje utha dena = set_alarm{at=05:30}", "wake me up at 5:30 = set_alarm{at=05:30}", "set an alarm for 6 am = set_alarm{at=06:00}", "alarm 7 baje ka = set_alarm{at=07:00}", "raat 10 baje ka alarm = set_alarm{at=22:00}",
            "kal subah 8 baje yaad dilana maths ka test hai = remind_me Maths ka test hai Tue 08:00", "shaam 6 baje yaad dilana tuition jana hai = remind_me Tuition jana hai Tue 18:00", "10 minute baad yaad dilana pani peena hai = remind_me Pani peena hai Mon 21:40", "mujhe raat 10 baje dawai ka yaad dilana = remind_me Dawai Mon 22:00",
            "kal yaad dilana maths ki copy leni hai = remind_me Maths ki copy leni hai Tue 08:00", "remind me tomorrow at 7 to call rahul = remind_me Call rahul Tue 07:00", "remind me to submit the project on wednesday at 9 am = remind_me Submit the project Wed 09:00", "set a reminder for tomorrow 8 am to pack my bag = remind_me Pack my bag Tue 08:00",
            "remind me in 2 hours to check the oven = remind_me check the oven Mon 23:30", "aadhe ghante baad yaad dilana gas band karni hai = remind_me Gas band karni hai Mon 22:00", "mujhe yaad dilana = reply{text=What should I remind you about, and when?}", "yaad dilana doodh lana hai = reply{text=When should I remind you?}", "remind me to call papa = reply{text=When should I remind you?}", "delete my reminders = clear_reminders", "aaj kya date hai = tell_date", "aaj ki date = tell_date", "battery kitni hai = system_status",
            // studying
            "my maths exam is on 10 january = exam{action=add, subject=Maths, date=2027-01-10}", "mera maths ka exam 10 january ko hai = exam{action=add, subject=Maths, date=2027-01-10}", "science test on wednesday = exam{action=add, subject=Science, date=2026-12-30}", "i have a physics test tomorrow = exam{action=add, subject=Physics, date=2026-12-29}",
            "hindi ka paper 12 tarikh ko hai = exam{action=add, subject=Hindi, date=2027-01-12}", "my chemistry exam is on january 20th = exam{action=add, subject=Chemistry, date=2027-01-20}", "physics exam in 5 days = exam{action=add, subject=Physics, date=2027-01-02}", "i have a blood test tomorrow = ai", "my exam is on 31 february = ai",
            "homework done = homework{action=done}", "maths ka homework ho gaya = homework{action=done, what=maths}", "kal tak maths ka homework page 42 = homework{action=add, what=page 42, subject=maths, due=2026-12-29}", "science ka homework hai chapter 3 questions wednesday tak = homework{action=add, what=chapter 3 questions, subject=science, due=2026-12-30}",
            "make questions from this photo = make_questions{from=photo}", "photo se questions banao = make_questions{from=photo}", "make 10 questions about the french revolution = make_questions{from=text, topic=french revolution}", "photosynthesis pe questions banao = make_questions{from=text, topic=photosynthesis}", "make questions about it = ai",
            "history pe quiz lo = study{mode=quiz, topic=history}", "ask me today's questions = study{mode=daily_5}", "aaj ke questions = study{mode=daily_5}", "main tumhe newton ke niyam samjhata hoon = study{mode=teach_back, topic=newton ke niyam}", "english practice karte hain = study{mode=language, topic=english}",
            "schedule whatsapp par bhejo = exam{action=whatsapp}", "send my schedule to rahul on whatsapp = exam{action=whatsapp, who=rahul}", "mera schedule calendar me daal do = exam{action=calendar}", "time table banao = exam{action=plan}",
            // more of the same, and what must stay with the AI
            "open whatsapp and message amritansh hi kya kar raha hai = send_text{who=amritansh, text=hi kya kar raha hai, app=whatsapp}", "whatsapp par amritansh ko message karo hi kya kar raha hai = send_text{who=amritansh, text=hi kya kar raha hai, app=whatsapp}", "message papa i'll be late = send_text{who=papa, text=i'll be late, app=whatsapp}",
            "message amit test hello bhai = send_text{who=amit test, text=hello bhai, app=whatsapp}", "mummy ko bol do main pahunch gaya = send_text{who=mummy, text=main pahunch gaya, app=whatsapp}", "rahul se puchho kal aayega kya = send_text{who=rahul, text=kal aayega kya, app=whatsapp}", "send a message to papa = ai",
            "block everything = block{name=everything}", "sab block kar do = block{name=everything}", "block all apps except whatsapp = block{name=everything}", "block all apps except whatsapp and youtube = block{name=everything} unblock{name=youtube}", "unblock everything = unblock{name=everything}", "kya kya block hai = show_block_list",
            "start timer = start_focus", "timer lagao = start_focus", "start a timer for 10 minutes = start_focus{minutes=10}", "wake me up in 20 minutes = set_timer{seconds=1200, label=Wake up}", "20 minute baad jagana = set_timer{seconds=1200, label=Wake up}", "turn on sleep mode = limits{what=sleep, on=true, from=22:30, to=06:00}",
            "brightness kam karo = change_brightness{delta=-20}", "wifi on karo = open_panel{what=wifi}", "net band karo = open_panel{what=mobile data}", "band karo = stop", "chup raho = stop", "play next = media_control{action=next}", "stop the music = media_control{action=play_pause}", "back jao = phone_key{key=back}",
            "arijit singh ka gaana = play_youtube{query=arijit singh songs}", "youtube pe arijit singh ke gaane chalao = play_youtube{query=arijit singh songs}", "mera naam ansh hai = remember{fact=My name is Ansh}", "mera roll number 23 hai yaad rakhna = remember{fact=Mera roll number 23 hai}", "make a timetable for my exams = exam{action=plan}",
            "pollution par essay likho = ai", "write an essay on pollution = ai", "check my answer = ai", "show the answer = ai", "mujhe neend aa rahi hai = ai", "newton ka second law samjhao = ai", "photosynthesis kya hota hai = ai", "ephemeral ka matlab kya hai = ai", "is tomorrow a holiday = ai", "kal chutti hai kya = ai",
            // the rest
            "paste it in notepad = clipboard{action=paste, into=notepad}", "open notes and paste this = clipboard{action=paste, into=notes}", "write a note: buy milk = clipboard{action=paste, into=notes, text=Buy milk}", "doodh lana hai note kar lo = clipboard{action=paste, into=notes, text=Doodh lana hai}",
            "take a photo = open_application{name=camera}", "charbagh station ka rasta batao = web_search{query=charbagh station, engine=maps}", "navigate to the railway station = web_search{query=railway station, engine=maps}", "it says restricted setting = open_panel{what=restricted}",
            // Hindi letters
            "मम्मी को कॉल करो = call{who=mummy}", "सुबह 6 बजे का अलार्म लगाओ = set_alarm{at=06:00}", "इंस्टाग्राम और गेम्स ब्लॉक करो = block{name=instagram} block{name=games}", "कितना टाइम बचा है = focus_status", "मेरे अनरीड मैसेज पढ़ो = unread_messages", "सारे अनरीड चैट्स का रिप्लाई करो = answer_unread",
            "कल सुबह 8 बजे याद दिलाना मैथ्स का टेस्ट है = remind_me Maths ka test hai Tue 08:00", "मेरा मैथ्स का एग्जाम 10 जनवरी को है = exam{action=add, subject=Maths, date=2027-01-10}", "रात 11 बजे से सुबह 6 बजे तक सब बंद करो = limits{what=sleep, on=true, from=23:00, to=06:00}", "रील्स की लिमिट 20 मिनट करो = limits{what=reels_a_day, minutes=20}",
            "साइलेंट मोड ऑन करो = do_not_disturb{on=true}", "फोटो से क्वेश्चन बनाओ = make_questions{from=photo}", "शेड्यूल व्हाट्सएप पर भेजो = exam{action=whatsapp}", "आज क्या तारीख है = tell_date", "बैटरी कितनी है = system_status"};

    public static void main(String[] a) throws Exception {
        TimeZone.setDefault(TimeZone.getTimeZone("Asia/Kolkata"));
        Calendar c = Calendar.getInstance(); c.clear(); c.set(2026, 11, 28, 21, 30);
        final long now = c.getTimeInMillis();
        int bad = 0;
        for (String row : SAID) {
            int at = row.lastIndexOf(" = ");
            String said = row.substring(0, at), want = row.substring(at + 3), got;
            Understander u = new Understander(new LocalStore(File.createTempFile("mem", ".json"), () -> now), () -> now);
            StringBuilder b = new StringBuilder();
            for (Act x : u.read(said)) {
                if (b.length() > 0) b.append(' ');
                if (x.is("remind_me")) b.append("remind_me ").append(x.str("about")).append(' ').append(new SimpleDateFormat("EEE HH:mm", Locale.ENGLISH).format(new Date(now + x.num("seconds", 0) * 1000L)));
                else b.append(x);
            }
            got = b.length() == 0 ? "ai" : b.toString();
            if (!got.equals(want)) { bad++; System.out.println("MISS  " + said + "\n      want " + want + "\n      got  " + got); }
        }
        System.out.println(bad == 0 ? "ALL " + SAID.length + " EVERYDAY SENTENCES UNDERSTOOD" : bad + " of " + SAID.length + " MISSED");
        System.exit(bad == 0 ? 0 : 1);
    }
}
