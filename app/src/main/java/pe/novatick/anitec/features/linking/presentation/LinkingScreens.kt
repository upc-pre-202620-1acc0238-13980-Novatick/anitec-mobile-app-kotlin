package pe.novatick.anitec.features.linking.presentation
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.*
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.*
import androidx.compose.ui.draw.*
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.*
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.*
import androidx.navigation.compose.*
import pe.novatick.anitec.R
import pe.novatick.anitec.features.auth.domain.*
import pe.novatick.anitec.features.linking.domain.*
import pe.novatick.anitec.features.livestock.presentation.*
import pe.novatick.anitec.ui.components.*
import pe.novatick.anitec.ui.navigation.VeterinarianTab
import pe.novatick.anitec.ui.theme.*

@Composable internal fun LinkError(error: AuthFailure) {
 val res=when {
  error.code in listOf("INVITATION_ALREADY_EXISTS","ALREADY_LINKED")->R.string.lk_duplicate
  error.code=="LINKING_LIMIT_REACHED"->R.string.lk_limit
  error.code=="RECIPIENT_NOT_REGISTERED"->R.string.lk_recipient
  error.code=="INVITATION_EXPIRED" || error.status==409->R.string.lk_conflict
  error.status==401 || error.problem in listOf(AuthProblem.UNAUTHORIZED,AuthProblem.RELOGIN)->R.string.lk_session
  error.status==403->R.string.lk_denied
  error.status==404->R.string.lk_not_found
  error.status==429->R.string.lk_retry_after
  error.problem==AuthProblem.NETWORK->R.string.lk_network
  error.status==400->R.string.lk_email_error
  else->R.string.lk_error
 }
 LsNotice(stringResource(res),true)
}
@Composable private fun LinkFeedback(s: LinkingState,vm: LinkingViewModel,showReceipt: Boolean=false){
 s.error?.let {LinkError(it)}
 if(s.uncertain){LsNotice(stringResource(R.string.lk_uncertain),true);TextButton(onClick=vm::acknowledgeUncertain,enabled=!s.busy){LsText(stringResource(R.string.lk_ack),size=11,color=PrimaryGreen)}}
 if(showReceipt && s.notice=="sent")LsNotice(stringResource(R.string.lk_sent))
 if(s.notice=="unconfirmed")LsNotice(stringResource(R.string.lk_unconfirmed))
 val snackbar=remember {SnackbarHostState()}
 val notice=s.notice
 val message=when(notice){"rejected"->stringResource(R.string.lk_rejected);"revoked"->stringResource(R.string.lk_revoked);else->null}
 LaunchedEffect(notice){if(message!=null){snackbar.showSnackbar(message,duration=SnackbarDuration.Short);vm.consumeNotice(notice!!)}}
 SnackbarHost(snackbar)
 if(s.busy)LsLoading(stringResource(R.string.lk_loading))
}
@Composable private fun <T> LinkReadContent(read: LinkRead<T>,vm: LinkingViewModel,retry: ()->Unit=vm::refresh,content: @Composable (T)->Unit){
 if(read.loading)LsLoading(stringResource(R.string.lk_loading))
 read.error?.let {LinkError(it);TextButton(onClick=retry,enabled=!read.loading){LsText(stringResource(R.string.lk_reload),color=PrimaryGreen)}}
 read.value?.let {content(it)}
}
@Composable private fun LinkPage(title: String,subtitle: String,onRefresh: (()->Unit)?=null,refreshing:Boolean=false,content: @Composable ColumnScope.()->Unit){
 Column(Modifier.fillMaxSize().background(Color.White).imePadding().verticalScroll(rememberScrollState())){
  Box(Modifier.fillMaxWidth().height(30.dp).clip(CattleHeaderShape).background(PrimaryGreenAccent))
  Column(Modifier.padding(horizontal=28.dp,vertical=8.dp),verticalArrangement=Arrangement.spacedBy(10.dp)){
   Row(Modifier.fillMaxWidth(),verticalAlignment=Alignment.CenterVertically){Column(Modifier.weight(1f)){
    Text(title,fontFamily=Poppins,fontSize=24.sp,lineHeight=29.sp,fontWeight=androidx.compose.ui.text.font.FontWeight.Bold,color=PrimaryGreen)
    LsText(subtitle,size=12,color=NeutralSlate)
   };onRefresh?.let {TextButton(onClick=it,enabled=!refreshing,contentPadding=PaddingValues(4.dp)){LsText(stringResource(R.string.lk_reload),size=10,color=if(refreshing) NeutralSlate else PrimaryGreen)}}}
   content()
  }
 }
}
@Composable private fun LinkAvatar(name: String,size: Int=42){
 val initials=name.split(Regex("\\s+")).filter(String::isNotBlank).take(2).mapNotNull {it.firstOrNull()}.joinToString("").uppercase()
 Box(Modifier.size(size.dp).background(PrimaryGreenAccent,CircleShape),contentAlignment=Alignment.Center){LsText(initials,size=if(size>42)14 else 11,bold=true,color=Color.White)}
}
@Composable private fun LinkCard(onClick: (()->Unit)?=null,content: @Composable RowScope.()->Unit){
 Surface(Modifier.fillMaxWidth().then(if(onClick!=null)Modifier.clickable(onClick=onClick) else Modifier),shape=RoundedCornerShape(15.dp),color=Color.White,border=BorderStroke(1.dp,LivestockVisuals.Border)){
  Row(Modifier.padding(12.dp).heightIn(min=44.dp),verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(10.dp),content=content)
 }
}
@Composable private fun linkDate(value: String): String=formatObservationDate(value.take(10),LocalConfiguration.current.locales[0])
@Composable fun InviteVetScreen(vm: LinkingViewModel,back: ()->Unit){
 val s by vm.state.collectAsState();var email by remember {mutableStateOf("")};var touched by remember {mutableStateOf(false)}
 val language=LocalConfiguration.current.locales[0].language
 BackHandler(!s.busy){back()}
 AnimalPage(stringResource(R.string.lk_invite),back,busy=s.busy,subtitle=stringResource(R.string.lk_invite_sub),pinnedHeader=true){
  Box(Modifier.fillMaxWidth().height(124.dp),contentAlignment=Alignment.Center){
   Box(Modifier.size(108.dp).background(LivestockVisuals.Mint,CircleShape),contentAlignment=Alignment.Center){
    Box(Modifier.offset(x=(-4).dp,y=(-4).dp).rotate(-7f).size(61.dp,50.dp).background(PrimaryGreenAccent,RoundedCornerShape(14.dp)),contentAlignment=Alignment.Center){Icon(painterResource(R.drawable.link_mail_official),null,tint=Color.Unspecified,modifier=Modifier.size(38.dp))}
    Box(Modifier.offset(x=36.dp,y=20.dp).rotate(8f).size(47.dp).shadow(5.dp,RoundedCornerShape(15.dp)).background(Color.White,RoundedCornerShape(15.dp)),contentAlignment=Alignment.Center){Icon(painterResource(R.drawable.link_stethoscope_official),null,tint=Color.Unspecified,modifier=Modifier.size(32.dp))}
   }
  }
  LsText(stringResource(R.string.lk_email)+" *",size=12,bold=true)
  TextField(email,{email=it;touched=true},enabled=!s.busy && s.sent==null && !s.uncertain,singleLine=true,placeholder={LsText(stringResource(R.string.lk_email_hint),size=12,color=NeutralSlate)},
   keyboardOptions=KeyboardOptions(keyboardType=KeyboardType.Email),textStyle=TextStyle(fontFamily=Poppins,fontSize=13.sp),shape=RoundedCornerShape(13.dp),
   colors=TextFieldDefaults.colors(focusedContainerColor=LivestockVisuals.Pale,unfocusedContainerColor=LivestockVisuals.Pale,focusedIndicatorColor=Color.Transparent,unfocusedIndicatorColor=Color.Transparent),modifier=Modifier.fillMaxWidth().testTag("link_email"))
  if(touched && !validVetEmail(email))LsText(stringResource(R.string.lk_email_error),size=11,color=Color(0xFFAE4141))
  Row(Modifier.fillMaxWidth().background(Color(0xFFF4FCF7),RoundedCornerShape(13.dp)).padding(11.dp),horizontalArrangement=Arrangement.spacedBy(9.dp)){
   Icon(painterResource(R.drawable.link_shield_official),null,tint=Color.Unspecified,modifier=Modifier.size(20.dp));LsText(stringResource(R.string.lk_safety),Modifier.weight(1f),size=10,color=LivestockVisuals.Secondary)
  }
  LinkFeedback(s,vm,showReceipt=true)
  LsAction(stringResource(R.string.lk_send),{touched=true;vm.invite(email,language)},Modifier.fillMaxWidth().testTag("link_send"),primary=true,enabled=validVetEmail(email) && !s.busy && !s.uncertain && s.sent==null)
  if(s.sent!=null) LsAction(stringResource(R.string.lk_vets),back,Modifier.fillMaxWidth())
 }
}
@Composable fun RancherLinksScreen(vm: LinkingViewModel,invite: ()->Unit){
 val s by vm.state.collectAsState();var remove by remember {mutableStateOf<VetLink?>(null)}
 LinkPage(stringResource(R.string.lk_vets),stringResource(R.string.lk_vets_sub),vm::refresh,s.refreshing){
  LsAction(stringResource(R.string.lk_invite),{vm.newInvite();invite()},Modifier.fillMaxWidth(),primary=true,enabled=!s.busy,icon=R.drawable.ls_mail_official)
  LinkFeedback(s,vm)
  LsText(stringResource(R.string.lk_linked),Modifier.padding(top=4.dp),bold=true)
  LinkReadContent(s.links,vm){links->
   if(links.isEmpty())LsNotice(stringResource(R.string.lk_no_links))
   links.forEach {link->LinkCard {
    LinkAvatar(link.vetName);Column(Modifier.weight(1f)){LsText(link.vetName,size=11,bold=true);LsText(stringResource(R.string.lk_since,linkDate(link.linkedAt)),size=9,color=NeutralSlate)}
    LinkMiniAction(stringResource(R.string.lk_remove),{remove=link},enabled=!s.busy && !s.uncertain,danger=true)

   }}
  }
  LsText(stringResource(R.string.lk_pending),Modifier.padding(top=8.dp),bold=true)
  s.sent?.let {sent->Surface(color=Color(0xFFFFFCF4),shape=RoundedCornerShape(15.dp),border=BorderStroke(1.dp,Color(0xFFF4E7C5))){Row(Modifier.fillMaxWidth().padding(12.dp),verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(10.dp)){
   Icon(painterResource(R.drawable.ls_mail_official),null,Modifier.size(20.dp),tint=Color(0xFFE1A62C));Column(Modifier.weight(1f)){LsText(sent.email,size=11,bold=true);LsText(stringResource(R.string.lk_pending_status),size=9,color=NeutralSlate)}
  }};LsText(stringResource(R.string.lk_sent_receipt),size=9,color=NeutralSlate)} ?: LsText(stringResource(R.string.lk_outgoing_unavailable),size=11,color=NeutralSlate)
 }
 remove?.let {link->RemoveVetDialog(link.vetName,{remove=null},{remove=null;vm.revoke(link.id)})}
}
@Composable private fun LinkMiniAction(label: String,onClick: ()->Unit,enabled: Boolean=true,primary: Boolean=false,danger: Boolean=false){
 val color=if(danger)Color(0xFFDF6262) else PrimaryGreen
 Box(Modifier.heightIn(min=48.dp).widthIn(min=64.dp),contentAlignment=Alignment.Center){
  Surface(onClick=onClick,enabled=enabled,shape=RoundedCornerShape(8.dp),color=if(primary) PrimaryGreenAccent else Color.White,
   border=BorderStroke(1.dp,if(primary)PrimaryGreenAccent else color),modifier=Modifier.heightIn(min=36.dp)) {
   Box(Modifier.padding(horizontal=9.dp,vertical=8.dp),contentAlignment=Alignment.Center){LsText(label,size=10,bold=primary,color=if(primary)Color.White else color)}
  }
 }
}
@Composable private fun PendingCards(s: LinkingState,vm: LinkingViewModel,compact: Boolean=false){
 LinkReadContent(s.pending,vm){items->
  if(items.isEmpty())LsNotice(stringResource(R.string.lk_no_requests))
  items.forEach {item->if(compact){LinkCard {
   LinkAvatar(item.farmerName)
   Column(Modifier.weight(1f)){LsText(item.farmerName,size=11,bold=true);LsText(stringResource(R.string.lk_date,linkDate(item.sentDate)),size=9,color=NeutralSlate)}
   LinkMiniAction(stringResource(R.string.lk_reject),{vm.respond(item.id,false)},enabled=!s.busy && !s.uncertain,danger=true)
   LinkMiniAction(stringResource(R.string.lk_accept),{vm.respond(item.id,true)},enabled=!s.busy && !s.uncertain,primary=true)
  }} else Surface(shape=RoundedCornerShape(17.dp),border=BorderStroke(1.dp,LivestockVisuals.Border),color=Color.White,modifier=Modifier.fillMaxWidth()){
   Column(Modifier.padding(15.dp),verticalArrangement=Arrangement.spacedBy(12.dp)){
    Row(horizontalArrangement=Arrangement.spacedBy(12.dp)){LinkAvatar(item.farmerName,58);Column(Modifier.weight(1f)){
     LsText(item.farmerName,size=12,bold=true);LsText(stringResource(R.string.lk_date,linkDate(item.sentDate)),size=10,color=NeutralSlate);LsText(stringResource(R.string.lk_request_detail),size=10,color=LivestockVisuals.Secondary)
    }}
    Row(horizontalArrangement=Arrangement.spacedBy(9.dp)){
     OutlinedButton({vm.respond(item.id,false)},Modifier.weight(1f).heightIn(min=48.dp).testTag("link_reject_"+item.id),enabled=!s.busy && !s.uncertain,shape=RoundedCornerShape(14.dp),border=BorderStroke(1.dp,Color(0xFFDF6262)),contentPadding=PaddingValues(horizontal=8.dp,vertical=10.dp)){LsText(stringResource(R.string.lk_reject),size=12,bold=true,color=Color(0xFFDF6262))}
     LsAction(stringResource(R.string.lk_accept),{vm.respond(item.id,true)},Modifier.weight(1f).testTag("link_accept_"+item.id),primary=true,enabled=!s.busy && !s.uncertain)
    }
   }
  }}
 }
}
@Composable fun VeterinarianFarmersScreen(vm: LinkingViewModel,detail: (String)->Unit,invitations: ()->Unit){
 val s by vm.state.collectAsState();var search by remember {mutableStateOf("")}
 LinkPage(stringResource(R.string.lk_farmers),s.farmers.value?.let {pluralStringResource(R.plurals.lk_link_count,it.size,it.size)} ?: stringResource(R.string.lk_farmer_sub),vm::refresh,s.refreshing){
  BasicTextField(search,{search=it},singleLine=true,textStyle=TextStyle(fontFamily=Poppins,fontSize=13.sp,color=LivestockVisuals.Ink),modifier=Modifier.fillMaxWidth().testTag("link_search"),decorationBox={editor->Row(Modifier.fillMaxWidth().heightIn(min=46.dp).background(LivestockVisuals.Pale,RoundedCornerShape(14.dp)).padding(14.dp),horizontalArrangement=Arrangement.spacedBy(9.dp)){
   Icon(painterResource(R.drawable.ic_search),null,Modifier.size(20.dp),tint=NeutralSlate);Box(Modifier.weight(1f)){if(search.isEmpty())LsText(stringResource(R.string.lk_search),color=NeutralSlate);editor()}
  }})
  LinkFeedback(s,vm)

  LsText(stringResource(R.string.lk_active),bold=true)
  LinkReadContent(s.farmers,vm){farmers->val found=farmers.filter {it.name.contains(search,true)}
   if(farmers.isEmpty())LsNotice(stringResource(R.string.lk_no_links)) else if(found.isEmpty())LsNotice(stringResource(R.string.lk_no_match))
   found.forEach {farmer->LinkCard({detail(farmer.id)}){
    LinkAvatar(farmer.name);Column(Modifier.weight(1f)){LsText(farmer.name,size=11,bold=true);LsText(pluralStringResource(R.plurals.lk_animals,if(farmer.animals==1L)1 else 2,farmer.animals)+" · "+pluralStringResource(R.plurals.lk_farm_count,farmer.farms.size,farmer.farms.size),size=10,color=NeutralSlate)}
    Icon(painterResource(R.drawable.link_chevron_official),null,tint=Color.Unspecified,modifier=Modifier.size(17.dp))
   }}
  }
  Row(Modifier.fillMaxWidth(),verticalAlignment=Alignment.CenterVertically){LsText(s.pending.value?.let {pluralStringResource(R.plurals.lk_pending_count,it.size,it.size)} ?: stringResource(R.string.lk_pending),Modifier.weight(1f),bold=true);TextButton(onClick=invitations){LsText(stringResource(R.string.lk_all),size=11,color=PrimaryGreen)}}
  PendingCards(s,vm,compact=true)
  LinkReadContent(s.capacity,vm){LsText(stringResource(R.string.lk_capacity_label,it.active,it.allowed),size=10,color=NeutralSlate)}
 }
}
@Composable fun VeterinarianInvitationsScreen(vm: LinkingViewModel,back: ()->Unit){
 val s by vm.state.collectAsState();AnimalPage(stringResource(R.string.lk_invitations),back,busy=s.busy,subtitle=stringResource(R.string.lk_requests),actions={TextButton(onClick=vm::refresh,enabled=!s.busy && !s.refreshing){LsText(stringResource(R.string.lk_reload),size=10,color=PrimaryGreen)}}){
  LinkFeedback(s,vm);PendingCards(s,vm)
 }
}
@Composable fun LinkedFarmerDetailScreen(vm: LinkingViewModel,id: String,back: ()->Unit,onAnimals: ()->Unit={}){
 val s by vm.state.collectAsState();val scoped=s.farmerContext==id
 val denied=scoped && s.farms.error?.status in listOf(403,404)
 val farmer=s.farmers.value?.find {it.id==id}?.takeUnless {denied};val link=s.links.value?.find {it.farmerId==id}
 LaunchedEffect(id){vm.refresh();vm.readFarms(id)}
 AnimalPage(farmer?.name ?: stringResource(R.string.lk_farmers),back,subtitle=stringResource(R.string.lk_farmer_sub)){
  LinkReadContent(s.farmers,vm){
   if(farmer==null)LsNotice(stringResource(R.string.lk_detail_lost),true) else {
    LinkCard {LinkAvatar(farmer.name,40);Column(Modifier.weight(1f),verticalArrangement=Arrangement.spacedBy(3.dp)){
     LsText(farmer.name,size=11,bold=true);link?.let {LsText(stringResource(R.string.lk_since,linkDate(it.linkedAt)),size=9,color=NeutralSlate)}
     LsText(stringResource(R.string.lk_access_active),Modifier.background(LivestockVisuals.Mint,RoundedCornerShape(10.dp)).padding(horizontal=7.dp,vertical=4.dp),size=9,bold=true,color=PrimaryGreen)
    }}
   }
  }
  LsText(stringResource(R.string.lk_farms),size=13,bold=true)
  LinkReadContent(if(scoped)s.farms else LinkRead(loading=true),vm,{vm.readFarms(id)}){farms->
   if(farms.isEmpty())LsNotice(stringResource(R.string.lk_no_farms))
   farms.forEach {farm->Surface(Modifier.fillMaxWidth(),shape=RoundedCornerShape(16.dp),color=Color.White,border=BorderStroke(1.dp,LivestockVisuals.Border)){
    Column {FarmerInfoRow(R.drawable.link_farm_official,stringResource(R.string.lk_establishment),farm.name,22.5427f,17.9991f)
     HorizontalDivider(color=LivestockVisuals.Border)
     FarmerInfoRow(R.drawable.link_location_official,stringResource(R.string.ls_location),farm.location?.takeIf(String::isNotBlank) ?: stringResource(R.string.ls_no_location),16.5f,20.9998f)
    }
   }}
   if(farmer!=null)LsAction(stringResource(R.string.lk_view_animals),onAnimals,Modifier.fillMaxWidth().testTag("linked_view_animals"),primary=true,icon=R.drawable.link_animals_action_official,iconSize=24)
  }
  TextButton(onClick={vm.refresh();vm.readFarms(id)}){LsText(stringResource(R.string.lk_reload),size=11,color=PrimaryGreen)}
 }
}
@Composable private fun FarmerInfoRow(icon: Int,label: String,value: String,width: Float,height: Float){
 Row(Modifier.fillMaxWidth().padding(12.dp),verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(11.dp)){
  Box(Modifier.width(24.dp),contentAlignment=Alignment.Center){Icon(painterResource(icon),null,tint=Color.Unspecified,modifier=Modifier.size(width.dp,height.dp))}
  Column(Modifier.weight(1f)){LsText(label,size=10,color=NeutralSlate);LsText(value,size=11,bold=true,color=PrimaryGreen)}
 }
}
@Composable fun LinkedAnimalsScreen(vm: LinkingViewModel,farmer: String,back: ()->Unit,onAnimal: (String)->Unit){
 val s by vm.state.collectAsState()
 var search by rememberSaveable(farmer) { mutableStateOf("") }
 var species by rememberSaveable(farmer) { mutableStateOf<String?>(null) }
 var farm by rememberSaveable(farmer) { mutableStateOf<String?>(null) }
 LaunchedEffect(farmer){vm.readAnimals(farmer)}
 AnimalPage(stringResource(R.string.lk_their_animals),back,subtitle=s.farmers.value?.firstOrNull {it.id==farmer}?.name ?: stringResource(R.string.lk_farmer_sub)){
  LsSearch(search,{search=it})
  LinkReadContent(if(s.farmerContext==farmer)s.animals else LinkRead(loading=true),vm,{vm.readAnimals(farmer)}){inventory->
   val allFarms = stringResource(R.string.lk_all_farms)
   val selectedFarm = farm?.takeIf(inventory.farmNames::containsKey)
   LaunchedEffect(inventory.farmNames) {
    if (farm != null && selectedFarm == null) farm = null
   }
   val farmChoices = listOf("" to allFarms) + inventory.farmNames.map { (id, name) -> id to name }
   AnimalSelect(
    stringResource(R.string.lk_filter_farm), selectedFarm?.let(inventory.farmNames::get) ?: allFarms,
    farmChoices, true, "linked_farm_filter",
   ) { farm = it.ifEmpty { null } }
   val speciesList=inventory.content.distinctBy {it.speciesId}
   Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),horizontalArrangement=Arrangement.spacedBy(7.dp)){
    FilterChip(species==null,{species=null},shape=RoundedCornerShape(20.dp),border=BorderStroke(0.dp,Color.Transparent),colors=FilterChipDefaults.filterChipColors(containerColor=LivestockVisuals.Pale,selectedContainerColor=PrimaryGreenMedium),label={LsText(stringResource(R.string.lk_all_species),size=10,color=if(species==null) Color.White else NeutralSlate)})
    speciesList.forEach {item->FilterChip(species==item.speciesId,{species=item.speciesId},shape=RoundedCornerShape(20.dp),border=BorderStroke(0.dp,Color.Transparent),colors=FilterChipDefaults.filterChipColors(containerColor=LivestockVisuals.Pale,selectedContainerColor=PrimaryGreenMedium),label={LsText(item.species,size=10,color=if(species==item.speciesId) Color.White else NeutralSlate)})}
   }
   val found = inventory.content.filterLinkedAnimals(search, species, selectedFarm)
   LsText(pluralStringResource(R.plurals.ls_result_count,found.size,found.size),size=11,color=NeutralSlate)
   if(found.isEmpty())LsNotice(stringResource(R.string.lk_no_animals))
   found.forEach { animal ->
    AnimalRow(animal, onClick = { onAnimal(animal.id) }, farmName = inventory.farmNames[animal.farmId])
   }
  }
 }
}
@Composable private fun observationRead(s: LinkingState,farmer: String,id: String): ReadState<List<pe.novatick.anitec.features.livestock.domain.AnimalObservation>> {
 val read=if(s.farmerContext==farmer && s.observationAnimalId==id)s.observations else LinkRead(loading=true)
 return ReadState(read.value,read.loading,read.error!=null)
}
@Composable fun LinkedAnimalDetailScreen(vm: LinkingViewModel,farmer: String,id: String,back: ()->Unit,allObservations: ()->Unit={},visitVm:VisitsViewModel?=null,registerCare:(()->Unit)?=null,openCare:(String)->Unit={},openHistory:()->Unit={}){
 var scheduleOpen by remember(farmer,id){mutableStateOf(false)}
 if(scheduleOpen && visitVm!=null)VisitScheduleModal(visitVm,{scheduleOpen=false},{scheduleOpen=false;vm.readToday()})
 val s by vm.state.collectAsState();LaunchedEffect(farmer,id){vm.readAnimal(farmer,id);vm.readObservations(farmer,id)}
 val read=if(s.farmerContext==farmer && s.animalId==id)s.animal else LinkRead(loading=true)
 AnimalDetailScreen(LivestockState(animalDetailId=id,animalDetail=ReadState(read.value,read.loading,read.error!=null),animalDetailError=read.error),back,{vm.readAnimal(farmer,id);vm.readObservations(farmer,id)},readOnly=true,observations={
  ReadOnlyObservationSection(observationRead(s,farmer,id),{vm.readObservations(farmer,id)},allObservations)
  read.value?.let{LatestCareSection(it,openCare,openHistory)}
  Row(horizontalArrangement=Arrangement.spacedBy(10.dp)){
   VeterinaryShortcut(stringResource(R.string.lk_schedule),R.drawable.link_schedule_official,Modifier.weight(1f).testTag("vet_schedule_unavailable"),available=visitVm!=null,onClick={visitVm?.begin(farmer,id);scheduleOpen=true})
   VeterinaryShortcut(stringResource(R.string.lk_record_care),R.drawable.link_attention_official,Modifier.weight(1f).testTag("vet_care_unavailable"),available=registerCare!=null,onClick={registerCare?.invoke()})
  }
 })
}
@Composable fun LinkedObservationsScreen(vm: LinkingViewModel,farmer: String,id: String,back: ()->Unit){
 val s by vm.state.collectAsState();LaunchedEffect(farmer,id){vm.readObservations(farmer,id)}
 ReadOnlyObservationList(observationRead(s,farmer,id),{vm.readObservations(farmer,id)},back)
}
@Composable fun VeterinaryLinkingShell(repo: LinkingRepository,profile: Profile,logout: ()->Unit){
 val vm=remember(repo,profile.id){LinkingViewModel(repo,profile.role)}
 val visits=remember(repo,profile.id){VisitsViewModel(repo,profile.role)}
 val care=remember(repo,profile.id){BasicCareViewModel(repo, profile.role, profileId = profile.id)}
 DisposableEffect(care){onDispose{care.close()}}
 val cs by care.state.collectAsState()
 val items by care.careItems.collectAsState()
 DisposableEffect(visits){onDispose{visits.close()}}
 val vs by visits.state.collectAsState()
 DisposableEffect(vm){onDispose{vm.close()}}
 val nav=rememberNavController();val entry by nav.currentBackStackEntryAsState();val route=entry?.destination?.route
 val tab=when{route=="home" || route=="care_create"->VeterinarianTab.HOME;route=="profile"->VeterinarianTab.PROFILE;route=="agenda" || route=="schedule" || route?.startsWith("visit/")==true || route?.startsWith("visit_care/")==true->VeterinarianTab.AGENDA;else->VeterinarianTab.RANCHERS}
 val s by vm.state.collectAsState()
 val labels=mapOf(VeterinarianTab.HOME to stringResource(R.string.lk_home),VeterinarianTab.AGENDA to stringResource(R.string.lk_agenda),VeterinarianTab.RANCHERS to stringResource(R.string.lk_farmers),VeterinarianTab.PROFILE to stringResource(R.string.lk_profile))
 val blocked=s.busy || vs.form.busy || vs.form.uncertain || vs.reschedule.busy || vs.reschedule.uncertain || cs.busy || items.adding
 val schedule:()->Unit={visits.begin();nav.navigate("schedule"){launchSingleTop=true}}
 val select:(HomeVisit)->Unit={visits.select(it);nav.navigate("visit/${it.id}/${it.time}")}
 Scaffold(containerColor=Color.White,bottomBar={VeterinarianBottomBar(tab,{selected->if(!blocked)nav.navigate(when(selected){VeterinarianTab.HOME->"home";VeterinarianTab.PROFILE->"profile";VeterinarianTab.AGENDA->"agenda";else->"farmers"}){launchSingleTop=true;popUpTo("home")}},labels)}){padding->Box(Modifier.padding(padding).consumeWindowInsets(padding)){
  NavHost(nav,startDestination="home"){
   composable("home"){VeterinaryHome(vm,profile,{nav.navigate("farmers")},{nav.navigate("invitations")},{nav.navigate("profile")},schedule,{visits.focusDay(VisitDay.current());nav.navigate("agenda")},select,vs.revision,onRegisterCare={nav.navigate("care_create"){launchSingleTop=true}})}
   composable("farmers"){VeterinarianFarmersScreen(vm,{nav.navigate("farmer/$it")},{nav.navigate("invitations")})}
   composable("invitations"){VeterinarianInvitationsScreen(vm){nav.popBackStack()}}
   composable("farmer/{id}"){LinkedFarmerDetailScreen(vm,it.arguments?.getString("id").orEmpty(),{nav.popBackStack()},{nav.navigate("farmer/${it.arguments?.getString("id")}/animals")})}
   composable("farmer/{id}/animals"){entry->val owner=entry.arguments?.getString("id").orEmpty();LinkedAnimalsScreen(vm,owner,{nav.popBackStack()}){nav.navigate("farmer/$owner/animal/$it")}}
   composable("farmer/{id}/animal/{animalId}"){entry->val owner=entry.arguments?.getString("id").orEmpty();val animal=entry.arguments?.getString("animalId").orEmpty();LinkedAnimalDetailScreen(vm,owner,animal,{nav.popBackStack()},{nav.navigate("farmer/$owner/animal/$animal/observations")},visits,{nav.navigate("care_new/$owner/$animal")},{nav.navigate("care/$animal/$it")},{care.readHistory(animal);nav.navigate("care_history/$animal"){launchSingleTop=true}})}
   composable("care_create") {
    BasicCareForm(care, back = { nav.popBackStack() }, reconcile = { owner, animal ->
     care.readHistory(animal)
     nav.navigate("farmer/$owner/animal/$animal") { popUpTo("care_create") { inclusive = true } }
    }) { owner, animal ->
     nav.navigate("farmer/$owner/animal/$animal") {
      popUpTo("care_create") { inclusive = true }
      launchSingleTop = true
     }
    }
   }
   composable("care_new/{owner}/{animal}") { entry ->
    val owner = entry.arguments?.getString("owner").orEmpty()
    val animal = entry.arguments?.getString("animal").orEmpty()
    val context = s.animal.value?.takeIf { it.id == animal && s.farmerContext == owner }
    BasicCareForm(care, owner, animal, context, { nav.popBackStack() }, reconcile = { selectedOwner, selectedAnimal ->
     vm.readAnimal(selectedOwner, selectedAnimal)
     care.readHistory(selectedAnimal)
     nav.popBackStack()
    }) { savedOwner, savedAnimal ->
     vm.readAnimal(savedOwner, savedAnimal, invalidate = true)
     nav.popBackStack()
    }
   }
   composable("care_history/{animal}") { entry ->
    val animal = entry.arguments?.getString("animal").orEmpty()
    MedicalHistoryScreen(care, animal, s.animal.value, { nav.popBackStack() }) {
     nav.navigate("care/$animal/$it") { launchSingleTop = true }
    }
   }
   composable("care/{animal}/{id}") { entry ->
    val animal = entry.arguments?.getString("animal").orEmpty()
    val id = entry.arguments?.getString("id").orEmpty()
    BasicCareDetail(care, animal, id, s.animal.value, { nav.navigate("care_items/$animal/$it") },
     edit = { nav.navigate("care_edit/$animal/$id") }) { nav.popBackStack() }
   }
   composable("care_edit/{animal}/{id}") { entry ->
    val animal = entry.arguments?.getString("animal").orEmpty()
    val id = entry.arguments?.getString("id").orEmpty()
    val target = remember(animal, id) {
     cs.detail?.takeIf { it.id == id && it.animalId == animal && care.canEditAttention(it) }
    }
    val owner = s.farmerContext.orEmpty()
    if (target != null && owner.isNotEmpty()) {
     BasicCareForm(care, owner, animal, s.animal.value?.takeIf { it.id == animal },
      back = { nav.popBackStack() }, reconcile = { _, _ -> nav.popBackStack() }, editing = target,
     ) { _, _ ->
      vm.readAnimal(owner, animal, invalidate = true)
      care.readHistory(animal)
      nav.popBackStack()
     }
    } else {
     AnimalPage(stringResource(R.string.cl_edit_attention), { nav.popBackStack() }) {
      LsNotice(stringResource(R.string.lk_denied), true)
     }
    }
   }
   composable("care_items/{animal}/{id}") { entry ->
    val animal = entry.arguments?.getString("animal").orEmpty()
    val id = entry.arguments?.getString("id").orEmpty()
    CareItemsScreen(care, animal, id, s.animal.value) { nav.popBackStack() }
   }
   composable("farmer/{id}/animal/{animalId}/observations"){entry->LinkedObservationsScreen(vm,entry.arguments?.getString("id").orEmpty(),entry.arguments?.getString("animalId").orEmpty()){nav.popBackStack()}}
   composable("profile"){pe.novatick.anitec.features.account.presentation.RancherProfileScreen(userName=profile.name+" "+profile.lastName,userEmail=profile.email,userRole=stringResource(R.string.lk_veterinarian_role),onLogoutClick=logout)}
   composable("agenda"){VisitsAgendaScreen(visits,schedule,select)}
   composable("schedule"){VisitScheduleScreen(visits,{nav.popBackStack()},{nav.popBackStack();nav.navigate("agenda"){launchSingleTop=true}})}
   composable("visit/{id}/{at}") { entry ->
    val visitId = entry.arguments?.getString("id").orEmpty()
    val at = entry.arguments?.getString("at")?.toLongOrNull() ?: 0L
    val register: ((HomeVisit) -> Unit)? = if (care.clinicalWritesEnabled) {
     { item -> nav.navigate("visit_care/" + item.id + "/" + item.time) }
    } else null
    VisitDetailScreen(
     visits, visitId, at, profile.name + " " + profile.lastName, register,
     onRescheduled = { item ->
      nav.navigate("visit/${item.id}/${item.time}") { popUpTo(entry.destination.id) { inclusive = true } }
     },
     associatedCare = { item ->
      val attention = item.attentionId
      val animal = item.animalId
      val owner = item.farmerId
      if (attention != null && animal != null && owner != null) {
       val target = animal to attention
       LaunchedEffect(target) { care.read(attention, animal) }
       if (cs.readTarget != target || cs.reading) LsLoading(stringResource(R.string.lk_loading))
       if (cs.readTarget == target) {
        cs.readError?.let {
         VisitReadError(it)
         LsAction(stringResource(R.string.lk_reload), { care.read(attention, animal) })
        }
        cs.detail?.takeIf { it.id == attention && it.animalId == animal }?.let { detail ->
         val editable = care.canEditAttention(detail)
         LsAction(stringResource(if (editable) R.string.cl_edit_attention else R.string.vis_view_attention), {
          vm.readAnimal(owner, animal)
          val path = if (editable) "care_edit" else "care"
          nav.navigate("$path/$animal/$attention") { launchSingleTop = true }
         }, Modifier.fillMaxWidth().testTag("visit_associated_care"), icon = if (editable) R.drawable.ic_edit else null)
        }
       }
      }
     },
    ) { nav.popBackStack() }
   }
   composable("visit_care/{id}/{at}") { entry ->
    val id = entry.arguments?.getString("id").orEmpty()
    val at = entry.arguments?.getString("at")?.toLongOrNull() ?: 0L
    val appointment = vs.detail?.takeIf { it.id == id && it.time == at && it.status == "PROGRAMADA" }
    val owner = appointment?.farmerId
    val animal = appointment?.animalId
    LaunchedEffect(id, at) {
     if (vs.detail?.id != id) visits.loadDetail(id, VisitDay.current(at))
    }
    val context = s.animal.value?.takeIf { it.id == animal && s.farmerContext == owner }
    LaunchedEffect(owner, animal) {
     if (owner != null && animal != null && context == null) vm.readAnimal(owner, animal)
    }
    if (appointment != null && owner != null && animal != null && context != null && care.clinicalWritesEnabled) {
     BasicCareForm(care, owner, animal, context, { nav.popBackStack() },
      reconcile = { _, _ -> nav.popBackStack() }, visit = appointment,
      confirmed = { result ->
       visits.careRecorded(appointment)
       vm.readAnimal(owner, animal, invalidate = true)
       nav.navigate("care/" + animal + "/" + result.id) { popUpTo("visit_care/{id}/{at}") { inclusive = true } }
      },
     ) { _, _ -> }
    } else {
     AnimalPage(stringResource(R.string.lk_record_care), { nav.popBackStack() }) {
      val issue = vs.detailError ?: s.animal.error.takeIf { s.animalId == animal }
      when {
       issue != null -> {
        LsNotice(animalFailureText(issue), true)
        LsAction(stringResource(R.string.lk_reload), {
         if (owner != null && animal != null) vm.readAnimal(owner, animal) else visits.loadDetail(id, VisitDay.current(at))
        })
       }
       vs.detail?.id == id && appointment == null -> LsNotice(stringResource(R.string.cl_visit_unavailable))
       else -> LsLoading(stringResource(R.string.lk_loading))
      }
     }
    }
   }
  }
 }}
}
