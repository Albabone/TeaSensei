package com.teasensei.app

import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

internal val TeaRound = RoundedCornerShape(28.dp)
internal val TeaSoft = RoundedCornerShape(20.dp)
internal val Ivory = Color(0xFFF7F5EF)
internal val Ink = Color(0xFF242A25)
internal val Sage = Color(0xFF758F78)
internal val Clay = Color(0xFF966B4F)
internal val TeaGold = Color(0xFFC4A278)
internal val Midnight = Color(0xFF171B2F)
internal val NightSurface = Color(0xFF252941)
internal val NightInk = Color(0xFFF3F1E9)
internal val NightSage = Color(0xFFE1C38B)
internal val NightGold = Color(0xFFD0AD75)

internal fun teaColors(light:Boolean, amo:Boolean):ColorScheme = if(light) lightColorScheme(
    primary=Color(0xFF513B2D),onPrimary=Color(0xFFFFF8E9),primaryContainer=Color(0xFFE9E0D1),onPrimaryContainer=Color(0xFF513B2D),
    secondary=Color(0xFF885F46),onSecondary=Color.White,secondaryContainer=Color(0xFFF0E5D6),onSecondaryContainer=Color(0xFF624630),
    background=Ivory,surface=Color.White,onSurface=Ink,onBackground=Ink,
    surfaceVariant=Color(0xFFEAE5DB),onSurfaceVariant=Color(0xFF666359),outline=Color(0xFF9AA197),outlineVariant=Color(0xFFE3E3DB),
    tertiary=Color(0xFF755B3A),
    surfaceContainer=Color(0xFFEFEEE7),surfaceContainerHigh=Color(0xFFE6E8DF),surfaceContainerLow=Color(0xFFF8F8F3)
) else darkColorScheme(
    primary=NightSage,onPrimary=Color(0xFF2D2536),primaryContainer=Color(0xFF3B3856),onPrimaryContainer=Color(0xFFF6E3C0),
    secondary=NightGold,onSecondary=Color(0xFF372514),secondaryContainer=Color(0xFF473622),onSecondaryContainer=Color(0xFFF0D5A9),
    background=if(amo)Color.Black else Midnight,surface=if(amo)Color(0xFF151515)else NightSurface,
    onSurface=NightInk,onBackground=NightInk,surfaceVariant=if(amo)Color(0xFF202020)else Color(0xFF30334D),onSurfaceVariant=Color(0xFFC1BED0),
    outline=Color(0xFF888399),outlineVariant=Color(0xFF47445B),tertiary=NightGold,
    surfaceContainer=if(amo)Color(0xFF101010)else Color(0xFF23263D),surfaceContainerHigh=if(amo)Color(0xFF202020)else Color(0xFF31344D),surfaceContainerLow=if(amo)Color(0xFF080808)else Color(0xFF1C2033)
)
internal val ZenSerif=FontFamily(Font(R.font.zen_serif))
internal val ZenSans=FontFamily(Font(R.font.zen_sans))
internal val TeaTypography=Typography(
    displayLarge=TextStyle(fontFamily=ZenSerif,fontWeight=FontWeight.Normal,fontSize=51.sp,lineHeight=55.sp,letterSpacing=(-1.5).sp),
    displayMedium=TextStyle(fontFamily=ZenSerif,fontWeight=FontWeight.Normal,fontSize=41.sp,lineHeight=47.sp,letterSpacing=(-.9).sp),
    headlineLarge=TextStyle(fontFamily=ZenSerif,fontWeight=FontWeight.Normal,fontSize=32.sp,lineHeight=38.sp,letterSpacing=(-.45).sp),
    headlineMedium=TextStyle(fontFamily=ZenSerif,fontSize=28.sp,lineHeight=33.sp),
    headlineSmall=TextStyle(fontFamily=ZenSerif,fontSize=24.sp,lineHeight=29.sp),
    titleLarge=TextStyle(fontFamily=ZenSans,fontWeight=FontWeight.SemiBold,fontSize=21.sp,lineHeight=27.sp,letterSpacing=(-.25).sp),
    titleMedium=TextStyle(fontFamily=ZenSans,fontWeight=FontWeight.SemiBold,fontSize=17.sp,lineHeight=23.sp),
    bodyLarge=TextStyle(fontFamily=ZenSans,fontSize=16.sp,lineHeight=24.sp),
    bodyMedium=TextStyle(fontFamily=ZenSans,fontSize=15.sp,lineHeight=22.sp),
    bodySmall=TextStyle(fontFamily=ZenSans,fontSize=13.sp,lineHeight=19.sp),
    labelLarge=TextStyle(fontFamily=ZenSans,fontWeight=FontWeight.SemiBold,fontSize=15.sp,lineHeight=20.sp),
    labelMedium=TextStyle(fontFamily=ZenSans,fontWeight=FontWeight.Medium,fontSize=13.sp,lineHeight=18.sp),
    labelSmall=TextStyle(fontFamily=ZenSans,fontSize=12.sp), titleSmall=TextStyle(fontFamily=ZenSans,fontWeight=FontWeight.Medium,fontSize=14.sp), displaySmall=TextStyle(fontFamily=ZenSerif,fontSize=34.sp,lineHeight=40.sp)
)
@Composable internal fun PrimaryAction(text:String,onClick:()->Unit,modifier:Modifier=Modifier,enabled:Boolean=true,icon:ImageVector?=null) {
    Button(onClick=onClick,enabled=enabled,modifier=modifier.fillMaxWidth().heightIn(min=58.dp),shape=RoundedCornerShape(32.dp),colors=ButtonDefaults.buttonColors(containerColor=MaterialTheme.colorScheme.primary,contentColor=MaterialTheme.colorScheme.onPrimary),contentPadding=PaddingValues(horizontal=18.dp,vertical=14.dp)) {
        if(icon!=null){Icon(icon,contentDescription=null,modifier=Modifier.size(21.dp));Spacer(Modifier.width(10.dp))}
        Text(text,style=MaterialTheme.typography.labelLarge)
    }
}
@Composable internal fun Muted(text:String,modifier:Modifier=Modifier){Text(text,modifier,color=MaterialTheme.colorScheme.onSurfaceVariant,style=MaterialTheme.typography.bodyMedium)}
@Composable internal fun SectionHead(text:String){Text(text,style=MaterialTheme.typography.titleLarge)}
@Composable internal fun TeaLink(title:String,subtitle:String?=null,icon:ImageVector?=null,onClick:()->Unit){
    Row(Modifier.fillMaxWidth().clip(TeaSoft).clickable(role=Role.Button,onClick=onClick).padding(vertical=13.dp,horizontal=6.dp).heightIn(min=48.dp),verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(14.dp)){
        if(icon!=null)Box(Modifier.size(42.dp).clip(RoundedCornerShape(14.dp)).background(MaterialTheme.colorScheme.primaryContainer),contentAlignment=Alignment.Center){Icon(icon,null,tint=MaterialTheme.colorScheme.onPrimaryContainer,modifier=Modifier.size(21.dp))}
        Column(Modifier.weight(1f)){Text(title,style=MaterialTheme.typography.titleMedium);if(subtitle!=null)Muted(subtitle)}
        Icon(Icons.Filled.KeyboardArrowRight,contentDescription=null,tint=MaterialTheme.colorScheme.onSurfaceVariant)
    }
}
@Composable internal fun TeaDivider(){HorizontalDivider(color=MaterialTheme.colorScheme.outlineVariant,thickness=.7.dp)}
@Composable internal fun PremiumNav(page:String,onNavigate:(String)->Unit){
    val items=listOf(Triple("Главная","Домой",Icons.Filled.Home),Triple("Каталог","Чаи",Icons.Filled.List),Triple("Заваривание","Заварить",Icons.Filled.PlayArrow),Triple("Профиль","Профиль",Icons.Filled.Person))
    val active=when(page){"Главная"->"Главная";"Каталог","О чае"->"Каталог";"Заваривание"->"Заваривание";else->"Профиль"}
    Box(Modifier.fillMaxWidth().navigationBarsPadding().padding(horizontal=16.dp,vertical=8.dp),contentAlignment=Alignment.Center){
        Surface(Modifier.widthIn(max=530.dp).fillMaxWidth(),color=MaterialTheme.colorScheme.surface.copy(alpha=.96f),shape=RoundedCornerShape(30.dp),shadowElevation=3.dp,
            border=BorderStroke(.7.dp,MaterialTheme.colorScheme.outlineVariant)){
            Row(Modifier.padding(6.dp),horizontalArrangement=Arrangement.spacedBy(4.dp)){
                items.forEach{(route,label,icon)->
                    val selected=active==route
                    val elevation by animateDpAsState(if(selected)2.dp else 0.dp,spring(),label="nav")
                    Surface(selected=selected,modifier=Modifier.weight(1f),shape=RoundedCornerShape(24.dp),color=if(selected)MaterialTheme.colorScheme.primaryContainer else Color.Transparent,tonalElevation=elevation,onClick={onNavigate(route)}){
                        Column(Modifier.padding(horizontal=2.dp,vertical=8.dp).heightIn(min=47.dp),horizontalAlignment=Alignment.CenterHorizontally,verticalArrangement=Arrangement.spacedBy(3.dp)){
                            Icon(icon,null,tint=if(selected)MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.onSurfaceVariant,modifier=Modifier.size(22.dp))
                            Text(label,fontFamily=ZenSans,fontSize=12.sp,fontWeight=if(selected)FontWeight.SemiBold else FontWeight.Medium,maxLines=2,overflow=TextOverflow.Ellipsis,color=if(selected)MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }
                }
            }
        }
    }
}
@OptIn(ExperimentalMaterial3Api::class)
@Composable internal fun TeaSheet(title:String,close:()->Unit,body:@Composable ColumnScope.()->Unit) {
    ModalBottomSheet(onDismissRequest=close,containerColor=MaterialTheme.colorScheme.surface,shape=RoundedCornerShape(topStart=32.dp,topEnd=32.dp),
        sheetState=rememberModalBottomSheetState(skipPartiallyExpanded=true)){
        Column(Modifier.fillMaxWidth().weight(1f,fill=false).verticalScroll(rememberScrollState()).padding(start=24.dp,end=24.dp,bottom=28.dp),verticalArrangement=Arrangement.spacedBy(16.dp)){
            Row(verticalAlignment=Alignment.CenterVertically){Text(title,style=MaterialTheme.typography.headlineSmall,modifier=Modifier.weight(1f));IconButton(onClick=close){Icon(Icons.Filled.Close,"Закрыть")}}
            body()
        }
    }
}
