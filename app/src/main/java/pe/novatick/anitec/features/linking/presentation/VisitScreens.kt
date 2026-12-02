package pe.novatick.anitec.features.linking.presentation

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.*
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.*
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.*
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.*
import androidx.compose.ui.res.*
import androidx.compose.ui.semantics.*
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.*
import androidx.compose.ui.window.*
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import pe.novatick.anitec.R
import pe.novatick.anitec.features.auth.domain.*
import pe.novatick.anitec.features.linking.domain.*
import pe.novatick.anitec.features.livestock.domain.careDateLabel
import pe.novatick.anitec.features.livestock.domain.civilDateAt
import pe.novatick.anitec.features.livestock.domain.validCareDate
import pe.novatick.anitec.features.livestock.presentation.*
import pe.novatick.anitec.ui.components.CattleHeaderShape
import pe.novatick.anitec.ui.theme.*
import java.text.DateFormat
import java.text.SimpleDateFormat
import java.util.*

@Composable internal fun visitDate(value:Long,pattern:String):String=SimpleDateFormat(pattern,LocalConfiguration.current.locales[0]).format(Date(value))
@Composable internal fun visitTime(value:Long)=DateFormat.getTimeInstance(DateFormat.SHORT,LocalConfiguration.current.locales[0]).format(Date(value))
private fun civil(value:Long)=SimpleDateFormat("yyyy-MM-dd",Locale.US).format(Date(value))
private fun shiftDay(day:VisitDay,amount:Int):VisitDay=Calendar.getInstance().apply{timeInMillis=day.start;add(Calendar.DAY_OF_MONTH,amount)}.let{VisitDay.current(it.timeInMillis)}
@Composable internal fun VisitReadError(error:AuthFailure){
 LsNotice(stringResource(when{error.status==403->R.string.lk_denied;error.status==404->R.string.vis_missing;error.status==400 || error.code=="INVALID_DATE"->R.string.vis_invalid;error.problem in listOf(AuthProblem.RELOGIN,AuthProblem.UNAUTHORIZED)->R.string.lk_session;else->R.string.vis_read_error}),true)
}
@Composable
internal fun VisitRows(items: List<HomeVisit>, select: ((HomeVisit) -> Unit)?) {
 val now = rememberVisitClock(items)
 Surface(Modifier.fillMaxWidth(), shape = RoundedCornerShape(16.dp), color = Color.White,
  border = BorderStroke(1.dp, LivestockVisuals.Border)) {
  Column {
   items.forEachIndexed { index, item ->
    if (index > 0) HorizontalDivider(color = LivestockVisuals.Border)
    val status = item.displayStatus(now)
    val modifier = Modifier.fillMaxWidth().testTag("visit_" + item.id)
    Row(
     (if (select == null) modifier else modifier.clickable { select(item) }).padding(horizontal = 10.dp, vertical = 13.dp),
     verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(9.dp),
    ) {
     LsText(visitTime(item.time), size = 10, bold = true, color = PrimaryGreen)
     VisitStatusDot(status)
     Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
      LsText(item.reason?.takeIf(String::isNotBlank) ?: stringResource(R.string.lk_visit), size = 11, bold = true)
      LsText(listOfNotNull(item.animal, item.farmer).joinToString(" · "), size = 9, color = NeutralSlate)
     }
     if (select != null) Icon(painterResource(R.drawable.visit_chevron_official), null, Modifier.size(17.dp), tint = Color.Unspecified)
    }
   }
  }
 }
}
@Composable fun VisitsAgendaScreen(vm:VisitsViewModel,schedule:()->Unit,select:(HomeVisit)->Unit){
 val s by vm.state.collectAsState();var picker by remember{mutableStateOf(false)}
 LifecycleEventEffect(Lifecycle.Event.ON_RESUME) { vm.load() }
 if(picker)VisitDatePicker(s.day.start,{picker=false}){vm.load(VisitDay.current(it));picker=false}
 Column(Modifier.fillMaxSize().background(Color.White).verticalScroll(rememberScrollState())){
  Box(Modifier.fillMaxWidth().height(30.dp).clip(CattleHeaderShape).background(PrimaryGreenAccent))
  Column(Modifier.padding(horizontal=28.dp,vertical=16.dp),verticalArrangement=Arrangement.spacedBy(12.dp)){
   Column(verticalArrangement=Arrangement.spacedBy(3.dp)){
    LsText(stringResource(R.string.vis_agenda),size=24,bold=true,color=PrimaryGreen)
    LsText(stringResource(R.string.vis_agenda_sub),size=13,color=NeutralSlate)
   }
   Row(Modifier.fillMaxWidth(),verticalAlignment=Alignment.CenterVertically){
    IconButton({vm.load(shiftDay(s.day,-5))},Modifier.size(48.dp).testTag("vis_previous_days")){Icon(painterResource(R.drawable.ic_arrow_left),stringResource(R.string.vis_previous),Modifier.size(18.dp),tint=PrimaryGreen)}
    TextButton({picker=true},Modifier.weight(1f).testTag("vis_calendar")){LsText(visitDate(s.day.start,"MMMM yyyy"),size=12,bold=true,color=PrimaryGreen)}
    IconButton({vm.load(shiftDay(s.day,5))},Modifier.size(48.dp).testTag("vis_next_days")){Icon(painterResource(R.drawable.link_chevron_official),stringResource(R.string.vis_next),Modifier.size(17.dp),tint=PrimaryGreen)}
   }
   Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.spacedBy(8.dp)){
    (-2..2).forEach{offset->val day=shiftDay(s.day,offset);val selected=offset==0
     Surface(onClick={vm.load(day)},shape=RoundedCornerShape(16.dp),color=if(selected)PrimaryGreenMedium else LivestockVisuals.Pale,modifier=Modifier.weight(1f).testTag("vis_day_"+civil(day.start))){
      Column(Modifier.heightIn(min=57.dp).padding(vertical=7.dp),horizontalAlignment=Alignment.CenterHorizontally){
       LsText(visitDate(day.start,"EEE").uppercase(LocalConfiguration.current.locales[0]),size=9,color=if(selected)Color.White else NeutralSlate)
       LsText(visitDate(day.start,"d"),size=20,bold=true,color=if(selected)Color.White else NeutralSlate)
      }
     }
    }
   }
   LsAction(stringResource(R.string.lk_schedule),schedule,Modifier.fillMaxWidth().testTag("vis_schedule"),primary=true,icon=R.drawable.ls_plus_official)
   LsText(visitDate(s.day.start,"EEEE, d MMMM"),bold=true)
   if(s.agenda.loading)LsLoading(stringResource(R.string.lk_loading))
   s.agenda.error?.let{VisitReadError(it);LsAction(stringResource(R.string.lk_reload),{vm.load()})}
   s.agenda.value?.let {
    if(it.isNotEmpty()) VisitRows(it,select)
    else if(!s.agenda.loading && s.agenda.error==null) VeterinaryAgendaPlaceholder(today=true,available=true)
   }
  }
 }
}
@Composable fun VisitDetailScreen(
 vm: VisitsViewModel, id: String, at: Long, vetName: String,
 registerCare: ((HomeVisit) -> Unit)? = null,
 onRescheduled: ((HomeVisit) -> Unit)? = null,
 associatedCare: @Composable (HomeVisit) -> Unit = {},
 back: () -> Unit,
) {
 val s by vm.state.collectAsState();LaunchedEffect(id,at){vm.loadDetail(id,VisitDay.current(at))}
 val now = rememberVisitClock(listOfNotNull(s.detail))
 val reschedule = s.reschedule
 LaunchedEffect(reschedule.confirmed) {
  reschedule.confirmed?.let { if (vm.closeReschedule()) onRescheduled?.invoke(it) }
 }
 if (reschedule.visit?.id == id) VisitRescheduleModal(vm, reschedule, s)
 AnimalPage(stringResource(R.string.vis_detail),back,subtitle=s.detail?.reason,titleSize=20){
  if(s.detailLoading)LsLoading(stringResource(R.string.lk_loading))
  s.detailError?.let{VisitReadError(it);LsAction(stringResource(R.string.lk_reload),{vm.loadDetail(id,VisitDay.current(at))})}
  s.detail?.takeIf { it.id == id }?.let{item->
   VisitDetailInformation(item,vetName)
   // The fresh agenda read only returns assigned visits with an active link.
   if (registerCare != null && s.detailVerified && item.hasCareRegistrationContext()) {
    LsAction(stringResource(R.string.lk_record_care), { registerCare(item) },
     Modifier.fillMaxWidth().testTag("visit_register_care"), primary = true, icon = R.drawable.link_attention_official)
   }
   if (onRescheduled != null && vm.canReschedule(s, now))
    LsAction(stringResource(R.string.vis_reschedule), vm::beginReschedule,
     Modifier.fillMaxWidth().testTag("visit_reschedule"), icon = R.drawable.link_calendar_official)
   if (s.detailVerified && item.status == "COMPLETADA" && item.attentionId != null)
    associatedCare(item)
  }
 }
}

@Composable
private fun VisitRescheduleModal(vm: VisitsViewModel, form: VisitRescheduleState, state: VisitsState) {
 val locked = form.busy || form.uncertain
 var datePicker by remember { mutableStateOf(false) }
 var timePicker by remember { mutableStateOf(false) }
 if (datePicker) VisitDatePicker(visitLocalMillis(form.date, "12:00") ?: System.currentTimeMillis(), { datePicker = false }) {
  vm.rescheduleDate(civil(it))
  datePicker = false
 }
 if (timePicker) VisitTimePicker(form.time, { timePicker = false }) {
  vm.rescheduleTime(it)
  timePicker = false
 }
 VisitOverlay(stringResource(R.string.vis_reschedule), { vm.closeReschedule() }, locked, "visit_reschedule_modal", actions = {
  LsAction(stringResource(R.string.lk_cancel), { vm.closeReschedule() }, Modifier.weight(1f), enabled = !locked)
  LsAction(stringResource(R.string.vis_save_short), vm::saveReschedule, Modifier.weight(1f).testTag("vis_reschedule_save"),
   primary = true, enabled = !locked && vm.canReschedule(state) && state.detail?.time == form.visit?.time)
 }) {
  VisitPickerField(stringResource(R.string.vis_date),
   visitLocalMillis(form.date, "12:00")?.let { visitDate(it, "dd/MM/yyyy") } ?: stringResource(R.string.vis_date_hint),
   R.drawable.link_calendar_official, 20, Modifier.fillMaxWidth().testTag("vis_reschedule_date"), !locked) { datePicker = true }
  VisitPickerField(stringResource(R.string.vis_time), form.time.ifBlank { "--:--" },
   R.drawable.visit_clock_official, 16, Modifier.fillMaxWidth().testTag("vis_reschedule_time"), !locked) { timePicker = true }
  if (form.busy) LsLoading(stringResource(R.string.vis_saving))
  form.error?.let {
   if (it.status == 409) LsNotice(stringResource(R.string.vis_reschedule_conflict), true)
   else if (!form.uncertain) VisitReadError(it)
  }
  if (form.uncertain) {
   LsNotice(stringResource(R.string.vis_reschedule_uncertain), true)
   LsAction(stringResource(R.string.vis_check), vm::checkReschedule, enabled = !form.busy)
  }
 }
}
@Composable internal fun VisitDetailInformation(item:HomeVisit,vetName:String,animalLabel:String=item.animal ?: item.animalId.orEmpty(),activityType:String?=null){
   val state = item.displayStatus(rememberVisitClock(listOf(item)))
   val bannerColor = when (state) {
    VisitDisplayStatus.OVERDUE -> Color(0xFFB84047)
    VisitDisplayStatus.CANCELLED, VisitDisplayStatus.UNKNOWN -> Color(0xFF596572)
    else -> PrimaryGreenAccent
   }
   Surface(Modifier.fillMaxWidth(), shape = RoundedCornerShape(18.dp), color = bannerColor) {
    Row(Modifier.padding(18.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp)) {
     Box(Modifier.size(53.dp).background(Color.White.copy(alpha = .16f), RoundedCornerShape(15.dp)), contentAlignment = Alignment.Center) {
      if (state == VisitDisplayStatus.OVERDUE) {
       Box(Modifier.size(32.dp).background(Color.White, CircleShape), contentAlignment = Alignment.Center) {
        LsText("!", size = 20, bold = true, color = bannerColor)
       }
      } else {
       Icon(painterResource(R.drawable.visit_banner_calendar_official), null, Modifier.size(32.dp), tint = Color.Unspecified)
      }
     }
     Column(Modifier.weight(1f)) {
      LsText(visitDate(item.time, "EEEE, d MMMM").uppercase(LocalConfiguration.current.locales[0]), size = 8, bold = true, color = Color.White)
      LsText(visitTime(item.time), size = 28, bold = true, color = Color.White)
     }
    }
   }
   VisitStatusStrip(state)
   LsText(stringResource(R.string.vis_information),Modifier.padding(top=8.dp),bold=true)
   Surface(Modifier.fillMaxWidth(),shape=RoundedCornerShape(16.dp),border=BorderStroke(1.dp,LivestockVisuals.Border),color=Color.White){Column{
    VisitInfo(R.drawable.visit_animal_official,22,16,stringResource(R.string.vis_animal),animalLabel)
    VisitInfo(R.drawable.visit_person_official,25,25,stringResource(R.string.vis_farmer),item.farmer)
    VisitInfo(R.drawable.visit_vet_official,20,20,stringResource(R.string.lk_veterinarian_role),vetName)
    VisitInfo(R.drawable.visit_reason_official,20,20,stringResource(R.string.vis_reason),item.reason?.takeIf(String::isNotBlank) ?: stringResource(R.string.lk_visit),last=activityType==null)
    if(activityType!=null)VisitInfo(R.drawable.visit_reason_official,20,20,stringResource(R.string.fv_type),activityType,last=true)
   }}
}
@Composable private fun VisitInfo(icon:Int,width:Int,height:Int,label:String,value:String,last:Boolean=false){
 Row(Modifier.fillMaxWidth().padding(12.dp),verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(11.dp)){
  Box(Modifier.width(25.dp),contentAlignment=Alignment.Center){Icon(painterResource(icon),null,Modifier.size(width.dp,height.dp),tint=Color.Unspecified)}
  Column(Modifier.weight(1f)){LsText(label,size=10,color=NeutralSlate);LsText(value,size=11,bold=true,color=PrimaryGreen)}
 };if(!last)HorizontalDivider(color=LivestockVisuals.Border)
}
@Composable fun VisitScheduleScreen(vm:VisitsViewModel,back:()->Unit,confirmed:()->Unit){
 val s by vm.state.collectAsState();val locked=s.form.busy || s.form.uncertain
 val context=LocalContext.current;val saved=stringResource(R.string.vis_saved)
 BackHandler(locked){}
 LaunchedEffect(s.form.confirmed){if(s.form.confirmed!=null && vm.dismiss()){android.widget.Toast.makeText(context,saved,android.widget.Toast.LENGTH_SHORT).show();confirmed()}}
 AnimalPage(stringResource(R.string.lk_schedule),{if(vm.dismiss())back()},busy=locked,subtitle=stringResource(R.string.vis_access_only),pinnedHeader=true,titleSize=20){
  VisitFormFields(vm,s.form,false)
  Row(Modifier.fillMaxWidth().background(Color(0xFFF4FCF7),RoundedCornerShape(12.dp)).padding(horizontal=14.dp,vertical=6.dp),verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(8.dp)){
   Icon(painterResource(R.drawable.link_calendar_official),null,Modifier.size(20.dp),tint=PrimaryGreen);LsText(stringResource(R.string.vis_private_agenda),Modifier.weight(1f),size=9,color=LivestockVisuals.Secondary)
  }
  VisitFormFeedback(vm,s)
  LsAction(stringResource(R.string.vis_save),vm::save,Modifier.fillMaxWidth().testTag("vis_save"),primary=true,enabled=!locked && s.form.confirmed==null)
 }
}
@Composable fun VisitScheduleModal(vm:VisitsViewModel,cancel:()->Unit,confirmed:()->Unit){
 val s by vm.state.collectAsState();val locked=s.form.busy || s.form.uncertain
 val context=LocalContext.current;val saved=stringResource(R.string.vis_saved)
 LaunchedEffect(s.form.confirmed){if(s.form.confirmed!=null && vm.dismiss()){android.widget.Toast.makeText(context,saved,android.widget.Toast.LENGTH_SHORT).show();confirmed()}}
 VisitOverlay(stringResource(R.string.lk_schedule),{if(vm.dismiss())cancel()},locked,actions={
  Button({if(vm.dismiss())cancel()},Modifier.weight(1f).heightIn(min=48.dp).testTag("vis_cancel"),enabled=!locked,shape=RoundedCornerShape(15.dp),colors=ButtonDefaults.buttonColors(containerColor=Color(0xFFFFF0F0))){LsText(stringResource(R.string.lk_cancel),size=12,bold=true,color=Color(0xFFDF6262))}
  LsAction(stringResource(R.string.vis_save_short),vm::save,Modifier.weight(1f).testTag("vis_save"),primary=true,enabled=!locked && s.form.confirmed==null)
 }){VisitFormFields(vm,s.form,true);VisitFormFeedback(vm,s)}
}
@Composable private fun VisitFormFields(vm:VisitsViewModel,f:VisitFormState,modal:Boolean){
 val enabled=!f.busy && !f.uncertain && (!modal || f.animals.value?.any{it.id==f.animal}==true);var datePicker by remember{mutableStateOf(false)};var timePicker by remember{mutableStateOf(false)}
 if(datePicker)VisitDatePicker(visitLocalMillis(f.date,"12:00") ?: System.currentTimeMillis(),{datePicker=false}){vm.date(civil(it));datePicker=false}
 if(timePicker)VisitTimePicker(f.time,{timePicker=false}){vm.time(it);timePicker=false}
 if(!modal){
  if(f.farmers.loading)LsLoading(stringResource(R.string.lk_loading))
  f.farmers.error?.let{VisitReadError(it);LsAction(stringResource(R.string.lk_reload),{vm.begin()})}
  AnimalSelect(stringResource(R.string.vis_farmer)+" *",f.farmers.value?.firstOrNull{it.id==f.owner}?.name ?: stringResource(R.string.vis_select),f.farmers.value.orEmpty().map{it.id to it.name},enabled,"vis_farmer",valueColor=if(f.owner==null)NeutralSlate else LivestockVisuals.Ink,onSelect={vm.chooseOwner(it)})
  if(f.animals.loading)LsLoading(stringResource(R.string.lk_loading))
  f.animals.error?.let{VisitReadError(it);f.owner?.let{owner->LsAction(stringResource(R.string.lk_reload),{vm.chooseOwner(owner)})}}
  AnimalSelect(stringResource(R.string.vis_animal)+" *",f.animals.value?.firstOrNull{it.id==f.animal}?.let{it.name ?: it.code} ?: stringResource(R.string.vis_select),f.animals.value.orEmpty().map{it.id to (it.name ?: it.code)},enabled && f.owner!=null && !f.animals.loading,"vis_animal",valueColor=if(f.animal==null)NeutralSlate else LivestockVisuals.Ink,onSelect=vm::chooseAnimal)
 }else{
  if(f.farmers.loading || f.animals.loading)LsLoading(stringResource(R.string.lk_loading))
  f.farmers.error?.let{VisitReadError(it)};f.animals.error?.let{VisitReadError(it)}
  if(f.farmers.error!=null || f.animals.error!=null)LsAction(stringResource(R.string.lk_reload),{vm.begin(f.owner,f.animal)})
  if(f.farmers.value!=null && f.farmers.value.none{it.id==f.owner})LsNotice(stringResource(R.string.lk_denied),true)
  if(f.animals.value!=null && f.animals.value.none{it.id==f.animal})LsNotice(stringResource(R.string.animal_missing),true)
 }
 val reasonLabel=stringResource(R.string.vis_reason)
 Column(Modifier.fillMaxWidth(),verticalArrangement=Arrangement.spacedBy(6.dp)){
 LsText(reasonLabel+" *",size=12)
 BasicTextField(f.reason,vm::reason,enabled=enabled,textStyle=TextStyle(fontFamily=Poppins,fontSize=12.sp,color=LivestockVisuals.Ink),modifier=Modifier.fillMaxWidth().heightIn(min=48.dp).background(LivestockVisuals.Pale,RoundedCornerShape(14.dp)).padding(14.dp).testTag("vis_reason").semantics{contentDescription=reasonLabel},decorationBox={inner->Box{if(f.reason.isEmpty())LsText(stringResource(R.string.vis_reason_hint),size=12,color=NeutralSlate);inner()}})
 }
 val dateContent:@Composable (Modifier)->Unit={m->VisitPickerField(stringResource(R.string.vis_date)+" *",visitLocalMillis(f.date,"12:00")?.let{visitDate(it,"dd/MM/yyyy")} ?: stringResource(R.string.vis_date_hint),R.drawable.link_calendar_official,20,m.testTag("vis_date"),enabled){datePicker=true}}
 val timeContent:@Composable (Modifier)->Unit={m->VisitPickerField(stringResource(R.string.vis_time)+" *",f.time.ifBlank{"--:--"},R.drawable.visit_clock_official,16,m.testTag("vis_time"),enabled){timePicker=true}}
 if(modal){dateContent(Modifier.fillMaxWidth());timeContent(Modifier.fillMaxWidth())}else Row(horizontalArrangement=Arrangement.spacedBy(12.dp)){dateContent(Modifier.weight(1f));timeContent(Modifier.weight(1f))}
 if(f.attempted && !vm.canSave())LsNotice(stringResource(R.string.vis_invalid),true)
}
@Composable private fun VisitFormFeedback(vm:VisitsViewModel,s:VisitsState){
 val f=s.form;if(f.busy)LsLoading(stringResource(R.string.vis_saving))
 f.error?.let{VisitReadError(it)}
 if(f.uncertain){
  LsNotice(stringResource(R.string.vis_uncertain),true)
  LsAction(stringResource(R.string.vis_check),vm::checkUncertain,enabled=!f.busy)
  s.agenda.value?.forEach{LsText(visitTime(it.time)+" · "+(it.reason ?: "")+" · "+it.animal.orEmpty(),size=10)}
  LsAction(stringResource(R.string.vis_ack),vm::acknowledgeUncertain,enabled=f.checked && !f.busy)
 }
}
@Composable private fun VisitPickerField(label:String,value:String,icon:Int,size:Int,modifier:Modifier,enabled:Boolean,click:()->Unit){
 Column(modifier,verticalArrangement=Arrangement.spacedBy(6.dp)){LsText(label,size=12)
  Surface(onClick=click,enabled=enabled,shape=RoundedCornerShape(14.dp),color=LivestockVisuals.Pale,modifier=Modifier.fillMaxWidth().semantics{contentDescription=label}){
   Row(Modifier.heightIn(min=48.dp).padding(horizontal=14.dp,vertical=10.dp),verticalAlignment=Alignment.CenterVertically){LsText(value,Modifier.weight(1f),size=12,color=NeutralSlate);Icon(painterResource(icon),null,Modifier.size(size.dp),tint=Color.Unspecified)}
  }
 }
}
@Composable internal fun VisitOverlay(
 title: String, dismiss: () -> Unit, locked: Boolean = false, tag: String = "visit_modal",
 actions: @Composable RowScope.() -> Unit = {}, content: @Composable ColumnScope.() -> Unit,
) {
 Dialog({if(!locked)dismiss()},DialogProperties(usePlatformDefaultWidth=false,decorFitsSystemWindows=false,dismissOnBackPress=!locked,dismissOnClickOutside=!locked)){
  val view=LocalView.current;val window=generateSequence(view.parent){it.parent}.filterIsInstance<DialogWindowProvider>().firstOrNull()?.window
  SideEffect{window?.setDimAmount(0f);window?.clearFlags(android.view.WindowManager.LayoutParams.FLAG_DIM_BEHIND)}
  Box(Modifier.fillMaxSize()){
   Box(Modifier.matchParentSize().background(Color.Black.copy(alpha=.44f)).pointerInput(locked){detectTapGestures{if(!locked)dismiss()}})
   Box(Modifier.fillMaxSize().systemBarsPadding().imePadding().padding(22.dp),contentAlignment=Alignment.Center){
    Surface(Modifier.widthIn(max=332.dp).fillMaxWidth().heightIn(max=620.dp).testTag(tag),shape=RoundedCornerShape(20.dp),color=Color.White){
     Column(Modifier.padding(22.dp),verticalArrangement=Arrangement.spacedBy(12.dp)){
      Text(title,Modifier.fillMaxWidth(),fontFamily=Poppins,fontSize=20.sp,lineHeight=25.sp,fontWeight=FontWeight.Bold,color=PrimaryGreen,textAlign=TextAlign.Center)
      Column(Modifier.weight(1f,fill=false).verticalScroll(rememberScrollState()),verticalArrangement=Arrangement.spacedBy(10.dp),content=content)
      Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.spacedBy(9.dp),content=actions)
     }
    }
   }
  }
 }
}
@Composable
internal fun VisitDatePicker(initial: Long, dismiss: () -> Unit, choose: (Long) -> Unit) {
 CivilDatePicker(civil(initial), civilDateAt(System.currentTimeMillis()), dismiss) { day ->
  visitLocalMillis(day, "12:00")?.let(choose)
 }
}

@Composable
internal fun CivilDatePicker(
 selection: String, today: String, dismiss: () -> Unit, maxDate: String? = null, choose: (String) -> Unit,
) {
 val anchor = selection.takeIf(::validCareDate) ?: today
 var displayedMonth by rememberSaveable {
  mutableIntStateOf(anchor.take(4).toInt() * 12 + anchor.substring(5, 7).toInt() - 1)
 }
 val locale = LocalConfiguration.current.locales[0]
 val calendar = GregorianCalendar(TimeZone.getTimeZone("UTC"), Locale.ROOT).apply {
  gregorianChange = Date(Long.MIN_VALUE)
  clear()
  set(displayedMonth / 12, displayedMonth % 12, 1)
 }
 val year = calendar.get(Calendar.YEAR)
 val month = calendar.get(Calendar.MONTH)
 val firstColumn = (calendar.get(Calendar.DAY_OF_WEEK) + 5) % 7
 val dayCount = calendar.getActualMaximum(Calendar.DAY_OF_MONTH)
 val monthKey = String.format(Locale.ROOT, "%04d-%02d", year, month + 1)
 val names = java.text.DateFormatSymbols.getInstance(locale)
 val previousEnabled = year > 1 || month > Calendar.JANUARY
 val nextEnabled = (year < 9999 || month < Calendar.DECEMBER) &&
  (maxDate == null || monthKey < maxDate.take(7))
 VisitOverlay(stringResource(R.string.vis_date), dismiss, actions = {
  TextButton(dismiss, Modifier.testTag("calendar_cancel")) {
   LsText(stringResource(R.string.lk_cancel), color = PrimaryGreen)
  }
 }) {
  Row(verticalAlignment = Alignment.CenterVertically) {
   val previous = stringResource(R.string.calendar_previous)
   IconButton(
    { displayedMonth-- }, Modifier.testTag("vis_month_previous").semantics { contentDescription = previous },
    enabled = previousEnabled,
   ) { LsText("‹", size = 22, color = if (previousEnabled) PrimaryGreen else NeutralSlate) }
   LsText(names.months[month] + " " + year, Modifier.weight(1f).testTag("calendar_month"), size = 12, bold = true)
   val next = stringResource(R.string.calendar_next)
   IconButton(
    { displayedMonth++ }, Modifier.testTag("vis_month_next").semantics { contentDescription = next },
    enabled = nextEnabled,
   ) { LsText("›", size = 22, color = if (nextEnabled) PrimaryGreen else NeutralSlate) }
  }
  Row(Modifier.fillMaxWidth()) {
   for (column in 0..6) {
    val weekday = (column + 1) % 7 + 1
    Text(names.shortWeekdays[weekday], Modifier.weight(1f), fontFamily = Poppins,
     fontSize = 9.sp, textAlign = TextAlign.Center, color = LivestockVisuals.Secondary)
   }
  }
  val todayLabel = stringResource(R.string.calendar_today)
  for (week in 0 until (firstColumn + dayCount + 6) / 7) {
   Row(Modifier.fillMaxWidth()) {
    for (column in 0..6) {
     val day = week * 7 + column - firstColumn + 1
     if (day !in 1..dayCount) {
      Spacer(Modifier.weight(1f).height(44.dp))
     } else {
      val civilDay = monthKey + "-" + day.toString().padStart(2, '0')
      val isToday = civilDay == today
      val isSelected = civilDay == selection
      val enabled = maxDate == null || civilDay <= maxDate
      val contentLabel = careDateLabel(civilDay, locale)
      Surface(
       onClick = { choose(civilDay) }, enabled = enabled, color = Color.Transparent, shape = CircleShape,
       modifier = Modifier.weight(1f).heightIn(min=44.dp).testTag("vis_pick_" + civilDay).semantics {
        contentDescription = contentLabel
        selected = isSelected
        if (isToday) stateDescription = todayLabel
       },
      ) {
       Box(contentAlignment = Alignment.Center) {
        Box(
         Modifier.size(34.dp).background(if (isSelected) LivestockVisuals.Mint else Color.Transparent, CircleShape),
         contentAlignment = Alignment.Center,
        ) {
         LsText(day.toString(), size = 12, bold = isToday, color = if (enabled) LivestockVisuals.Ink else NeutralGrayDark)
        }
        if (isToday) Box(
         Modifier.align(Alignment.BottomCenter).padding(bottom = 5.dp).size(4.dp)
          .background(PrimaryGreen, CircleShape).testTag("calendar_today_dot"),
        )
       }
      }
     }
    }
   }
  }
 }
}
@Composable private fun VisitTimePicker(value:String,dismiss:()->Unit,choose:(String)->Unit){
 var hour by remember(value){mutableStateOf(TextFieldValue(value.substringBefore(':', "")))}
 var minute by remember(value){mutableStateOf(TextFieldValue(value.substringAfter(':', "")))}
 val valid=(hour.text.toIntOrNull() ?: -1) in 0..23 && (minute.text.toIntOrNull() ?: -1) in 0..59
 VisitOverlay(stringResource(R.string.vis_time),dismiss,actions={TextButton(dismiss){LsText(stringResource(R.string.lk_cancel),color=PrimaryGreen)};LsAction(stringResource(R.string.vis_choose),{choose(hour.text.padStart(2,'0')+":"+minute.text.padStart(2,'0'))},Modifier.weight(1f).testTag("vis_time_choose"),primary=true,enabled=valid)}){
  Row(horizontalArrangement=Arrangement.spacedBy(10.dp)){
   VisitTimeField(hour,{hour=it},R.string.vis_hour,"HH",Modifier.weight(1f).testTag("vis_hour"))
   VisitTimeField(minute,{minute=it},R.string.vis_minute,"MM",Modifier.weight(1f).testTag("vis_minute"))
  }
 }
}

@Composable
private fun VisitTimeField(value: TextFieldValue, change: (TextFieldValue) -> Unit, label: Int,
 placeholder: String, modifier: Modifier) {
 var hadFocus by remember { mutableStateOf(false) }
 var selectOnEntry by remember { mutableStateOf(false) }
 OutlinedTextField(
  value = value,
  onValueChange = { input ->
   val digits = input.text.filter { it in '0'..'9' }.take(2)
   if (selectOnEntry && input.text == value.text && input.selection.collapsed) {
    // The tap that grants focus can move the cursor after onFocusChanged selected the text.
    change(input.copy(selection = TextRange(0, input.text.length)))
   } else {
    change(if (digits == input.text) input else TextFieldValue(digits, TextRange(digits.length)))
   }
   selectOnEntry = false
  },
  modifier = modifier.onFocusChanged { focus ->
   if (focus.isFocused && !hadFocus) {
    selectOnEntry = value.text.isNotEmpty()
    if (selectOnEntry) change(value.copy(selection = TextRange(0, value.text.length)))
   }
   if (!focus.isFocused) selectOnEntry = false
   hadFocus = focus.isFocused
  },
  label = { LsText(stringResource(label), size = 12) },
  placeholder = { LsText(placeholder, size = 16, color = NeutralGrayDark) },
  keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
  textStyle = TextStyle(fontFamily = Poppins, fontSize = 20.sp, color = NeutralDark),
  singleLine = true,
 )
}
