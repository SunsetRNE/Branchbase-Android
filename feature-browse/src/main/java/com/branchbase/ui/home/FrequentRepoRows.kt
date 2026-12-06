package com.branchbase.ui.home

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.branchbase.browse.BrowseOwnedKey
import com.branchbase.browse.BrowseTextKey
import com.branchbase.browse.browseText
import com.branchbase.uikit.CardElevation
import com.branchbase.uikit.CardShape
import com.branchbase.uikit.cardSurface
import com.branchbase.uikit.icons.BranchbaseIcons
import com.branchbase.uikit.theme.CardShadowLevel
import com.branchbase.uikit.theme.ElementMotion
import com.branchbase.theme.Primer
import com.branchbase.uikit.theme.cardShadow
import com.branchbase.uikit.theme.iconTap

/**
 * 「常用仓库」管理页的**行 / 卡级只读渲染**（versionCode 460 / B6d）。
 *
 * ## 这一层搬了什么、没搬什么
 *
 * 搬进来的是「给一条数据就能画出来」的那一半：右上角的计数徽标、行尾对勾、抽屉里的信息徽标、
 * 「首页置顶仓库」抽屉（说明顺序规则 + 已置顶清单 + 单个移除 / 一次全部取消）、可置顶的仓库行。
 *
 * 留在壳里的是**取数与落盘**（规格 §1.4：这一页是「只读写混装」，只能函数级拆）：会话解析、
 * 候选全集的缓存直出与回源、置顶选择按账号读写、选满时的提示、以及页面骨架（标题栏 / 顶部与底部
 * 边缘渐隐 / 三态切换）。壳经「数据 + 回调」把行卡接回去。
 *
 * ## 文案
 *
 * 全部走 `browseText`：这一页独占的 6 个键（已置顶 N / 5、抽屉标题、全部取消置顶、候选总数、
 * 顺序说明、还没置顶任何仓库）读模块自己的资源；「移除」与「此项目暂无描述」是共享键
 * （壳里的发布编辑与另外两处仓库卡还在用同一句），由壳映射。
 */
@Composable
fun SelectionBadge(pinned: Int, limit: Int, onClick: () -> Unit) {
    val shape = RoundedCornerShape(10.dp)
    // ② 数字变化时轻轻弹一下：0.9 → 1（220ms）。这一粒是整页唯一的「计数器」，
    // 不弹的话，点卡片时用户的注意力在卡片上，右上角这个数变了也没人看见。
    // 首次组合不弹（否则每次进页都先缩一下，读成「闪了一下」）。
    val pulse = remember { Animatable(1f) }
    var pulseArmed by remember { mutableStateOf(false) }
    LaunchedEffect(pinned) {
        if (!pulseArmed) {
            pulseArmed = true
            return@LaunchedEffect
        }
        pulse.snapTo(0.9f)
        pulse.animateTo(1f, tween(ElementMotion.BADGE_MS))
    }
    Text(
        // 原来是「已选 N / 共 M（候选数）」：两个数字不是一回事，用户得先知道 M 是列表条数。
        // 改成「已置顶 N / 5」—— 分母就是上限，和抽屉里那行一致，也直接回答「还能再放几个」。
        text = browseText(BrowseOwnedKey.LABEL_FREQUENT_REPOS_PINNED_COUNT, pinned, limit),
        fontSize = 12.sp,
        fontWeight = FontWeight.Medium,
        color = Primer.Blue600,
        maxLines = 1,
        modifier = Modifier
            // 缩放只走绘制层：动画期间不重组、不重排
            .graphicsLayer {
                scaleX = pulse.value
                scaleY = pulse.value
            }
            .clip(shape)
            .background(Primer.InfoSurface, shape)
            .border(1.dp, Primer.Blue500.copy(alpha = 0.35f), shape)
            .clickable(onClick = onClick)
            .padding(horizontal = 10.dp, vertical = 4.dp),
    )
}

/** 行尾的对勾：槽位由父级固定，这里只负责「有 / 没有」的缩放淡入。 */
@Composable
fun PinCheckIcon(selected: Boolean) {
    Box(Modifier.size(20.dp), contentAlignment = Alignment.Center) {
        AnimatedVisibility(
            visible = selected,
            enter = fadeIn(tween(ElementMotion.BADGE_MS)) +
                scaleIn(tween(ElementMotion.BADGE_MS), initialScale = 0.6f),
            exit = fadeOut(tween(120)) + scaleOut(tween(120), targetScale = 0.8f),
        ) {
            // 纯装饰：整行已是 `selectable(role = Checkbox)`，选中态由读屏自己念，
            // 再挂一个 contentDescription 只会念两遍
            Icon(
                BranchbaseIcons.Filled.CheckCircle,
                contentDescription = null,
                tint = Primer.Blue500,
                modifier = Modifier.size(20.dp),
            )
        }
    }
}

/** 抽屉里的信息徽标：`accent` 表示状态色（已置顶），否则是中性色（规模 / 数量）。 */
@Composable
fun DrawerChip(text: String, accent: Boolean = false) {
    val shape = RoundedCornerShape(10.dp)
    Text(
        text = text,
        fontSize = 11.5.sp,
        fontWeight = FontWeight.Medium,
        color = if (accent) Primer.Blue600 else Primer.TextSecondary,
        maxLines = 1,
        modifier = Modifier
            .clip(shape)
            .background(if (accent) Primer.InfoSurface else Primer.Gray150, shape)
            .border(1.dp, if (accent) Primer.Blue500.copy(alpha = 0.35f) else Primer.Gray200, shape)
            .padding(horizontal = 8.dp, vertical = 3.dp),
    )
}

/**
 * 「首页置顶仓库」抽屉：说明顺序规则 + 集中展示已置顶 + 单个移除 / 一次全部取消。
 *
 * 原先这三件事拆在两处：说明文字与「清除」占着列表上方一整行（每进一次页都要看一遍，而它只在
 * 第一次有用），已置顶内容则散落在 20 张卡里靠蓝底一个个找。现在合并到「点徽标才出现」的一层里。
 *
 * 顺序就是首页的显示顺序（`selected` 本就是点选先后），所以这里不做二次排序 ——
 * 抽屉里的第 1 行就是首页左上角那一格。
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SelectedReposSheet(
    selected: List<String>,
    /** 候选全集条数 —— 第二个徽标要显示「共 N 个仓库」。 */
    total: Int,
    limit: Int,
    onRemove: (String) -> Unit,
    onClear: () -> Unit,
    onDismiss: () -> Unit,
) {
    val sheetState = rememberModalBottomSheetState()
    ModalBottomSheet(onDismissRequest = onDismiss, sheetState = sheetState) {
        Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp).padding(bottom = 12.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    browseText(BrowseOwnedKey.LABEL_FREQUENT_REPOS_PINNED),
                    fontSize = 15.sp,
                    fontWeight = FontWeight.Bold,
                    color = Primer.TextPrimary,
                )
                Spacer(Modifier.weight(1f))
                if (selected.isNotEmpty()) {
                    TextButton(onClick = onClear) {
                        // 「清除」太泛（清的是什么？），这颗按钮只做一件事：把首页那几个全撤了
                        Text(browseText(BrowseOwnedKey.ACTION_UNPIN_ALL), fontSize = 13.sp, color = Primer.Blue500)
                    }
                }
            }
            Spacer(Modifier.height(6.dp))
            // 两个徽标同一排：蓝的答「还能放几个」，灰的答「候选一共多少」——
            // 它们是两类信息（状态 vs 规模），用同一种底色会被读成一件事，所以分色。
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                DrawerChip(browseText(BrowseOwnedKey.LABEL_FREQUENT_REPOS_PINNED_COUNT, selected.size, limit), accent = true)
                DrawerChip(browseText(BrowseOwnedKey.LABEL_FREQUENT_REPOS_TOTAL_REPOS, total))
            }
            Spacer(Modifier.height(8.dp))
            Text(
                // 说明的落点换了：抽屉里列的是「已经置顶的」，所以要说的是「顺序」，
                // 而不是原来那句「点一下选中」（那是列表上的动作，写在抽屉里指代不明）。
                browseText(BrowseOwnedKey.NOTE_FREQUENT_REPOS_PIN_ORDER, limit),
                fontSize = 11.5.sp,
                color = Primer.TextSecondary,
                lineHeight = 17.sp,
                // 提示也做成一条底色块：它和上面两枚徽标是一组「规则说明」，
                // 单独一行灰字夹在两枚徽标与列表之间会显得像漏排的空行。
                modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(10.dp))
                    .background(Primer.Gray150).padding(horizontal = 10.dp, vertical = 6.dp),
            )
            Spacer(Modifier.height(10.dp))
            if (selected.isEmpty()) {
                Text(
                    browseText(BrowseOwnedKey.NOTE_FREQUENT_REPOS_SELECTED_EMPTY),
                    fontSize = 13.sp,
                    color = Primer.TextTertiary,
                    lineHeight = 18.sp,
                )
            } else {
                selected.forEachIndexed { index, fullName ->
                    Row(
                        // 与页面卡片同一套面（`ui/CardSurface.kt`），但降两档：
                        // 圆角 10dp、阴影 2dp —— 这些行在抽屉里、只隔 3dp，用 12dp + 4dp
                        // 会让相邻阴影糊成一片，反而看不出"一条一条"。
                        modifier = Modifier.fillMaxWidth().padding(vertical = 3.dp)
                            .cardSurface(shape = RoundedCornerShape(10.dp), level = CardShadowLevel.Subtle)
                            .padding(horizontal = 10.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        // 序号 = 首页的格子顺序，省得用户回首页数
                        Text(
                            "${index + 1}",
                            fontSize = 12.sp,
                            color = Primer.TextTertiary,
                            modifier = Modifier.width(18.dp),
                        )
                        Text(
                            fullName,
                            fontSize = 13.sp,
                            fontWeight = FontWeight.Medium,
                            color = Primer.Blue500,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f),
                        )
                        Icon(
                            BranchbaseIcons.Filled.Close,
                            contentDescription = browseText(BrowseTextKey.ACTION_REMOVE),
                            tint = Primer.IconSecondary,
                            modifier = Modifier.size(18.dp).iconTap { onRemove(fullName) },
                        )
                    }
                }
            }
        }
    }
}

/**
 * 可置顶的仓库行：**底色 = 选中态**（未选中白面 + 阴影 / 选中 InfoSurfaceStrong + 1.5dp Blue500 环）。
 *
 * 尺寸与字号跟另外两处仓库卡（首页「常用仓库」、个人页「热门仓库」）同一套参数：
 * 圆角 12dp（[CardShape]）/ 卡距 6dp / 内边距 h14·v8 / 名字 14sp / 描述 12sp·行高 15sp·限 2 行 /
 * 名字↔描述 2dp / 描述↔元信息 6dp。这一页原先还是上一代规格（12dp / 10dp / 14dp / 15sp / 13sp）——
 * 三处卡片各自演化过一次之后，这里成了唯一还胖的那个 —— 一行约多 22dp，20 行滚下来约多半屏。
 */
@Composable
fun PinnableRepoRow(repo: RepoSummary, selected: Boolean, onToggle: () -> Unit) {
    // 形状与阴影取共用卡片语言：与首页仓库卡同一套（ui/CardSurface.kt）
    val shape = CardShape
    val press = remember { MutableInteractionSource() }
    // ② 选中底色 180ms 渐变（ElementMotion.COLOR_MS）：原来是硬切 ——
    // 一次点按在列表里读成「闪了一下」，渐变才读得出「这一张被我钉到首页了」。
    val rowBg by animateColorAsState(
        targetValue = if (selected) Primer.InfoSurfaceStrong else Primer.BackgroundSecondary,
        animationSpec = tween(ElementMotion.COLOR_MS),
        label = "pinRowBg",
    )
    Row(
        modifier = Modifier
            .padding(start = 16.dp, end = 16.dp, bottom = 6.dp)
            .fillMaxWidth()
            // 阴影两态恒定：只在选中时加/收会"跳"一下，而边界靠蓝环就够。
            .cardShadow(level = CardElevation, shape = shape)
            .clip(shape)
            // 选中 = 浅蓝实底；未选中 = 白面（深色下是 #161B22），两种态都无框，
            // 框只在选中时以蓝环出现。
            .background(rowBg)
            // 蓝环只在选中时出现：它是「选中」的一部分，不是常驻装饰
            .then(if (selected) Modifier.border(1.5.dp, Primer.Blue500, shape) else Modifier)
            // indication = null + selectable(role = Checkbox)：整行是一个复选框，
            // 读屏会念「已选中 / 未选中」，比「一个带边框的按钮」准确
            .selectable(
                selected = selected,
                role = Role.Checkbox,
                interactionSource = press,
                indication = null,
                onClick = onToggle,
            )
            // 竖向比横向收得更狠：留白是这一行最高的成本项，横向再收会让文字贴边
            .padding(horizontal = 14.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    repo.fullName,
                    fontSize = 14.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = Primer.Blue500,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f, fill = false),
                )
                // 候选集里混着组织仓库、别人的协作仓库和复刻，徽标在这里比首页更有用
                RepoBadges(repo)
            }
            if (repo.desc.isNotBlank()) {
                Spacer(Modifier.height(2.dp))
                Text(
                    repo.desc,
                    fontSize = 12.sp,
                    // 显式写行高：12sp 走默认（≈16.2sp）会让两行描述多出 2dp
                    lineHeight = 15.sp,
                    color = Primer.TextSecondary,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
            } else {
                // 没有描述也是信息：与另外两处仓库卡同一句占位，节奏不断档，
                // 也不至于在这一页里出现「一行比邻居矮 15dp」的参差
                Spacer(Modifier.height(2.dp))
                Text(
                    text = browseText(BrowseTextKey.STATE_NO_REPO_DESCRIPTION),
                    fontSize = 11.sp,
                    lineHeight = 15.sp,
                    color = Primer.TextTertiary,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.fillMaxWidth(),
                )
            }
            Spacer(Modifier.height(6.dp))
            // 元信息用「图标 + 数字」，不走「标签 + 数字」拼接：
            // 拼接出来的句子没法翻译（i18n 规范：一条文案只表达一个完整句子）
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                if (repo.language != null) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Box(Modifier.size(10.dp).clip(CircleShape).background(langColor(repo.language)))
                        Spacer(Modifier.width(4.dp))
                        Text(repo.language, fontSize = 12.sp, color = Primer.TextSecondary)
                    }
                }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(BranchbaseIcons.Filled.Star, contentDescription = null, tint = Primer.IconSecondary, modifier = Modifier.size(14.dp))
                    Spacer(Modifier.width(2.dp))
                    Text(repo.stars, fontSize = 12.sp, color = Primer.TextSecondary)
                }
                if (repo.forks != null) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(BranchbaseIcons.Filled.CallSplit, contentDescription = null, tint = Primer.IconSecondary, modifier = Modifier.size(14.dp))
                        Spacer(Modifier.width(2.dp))
                        Text(repo.forks, fontSize = 12.sp, color = Primer.TextSecondary)
                    }
                }
            }
        }
        // 对勾的槽位**常驻**：原来用 `if (selected)` 时才加 10dp + 20dp，
        // 于是每次勾选/取消，这一行的文字列宽都会变一次、整段文字重排 —— 渐变底色再顺，
        // 文字还是会跳一下。现在槽位固定，只让图标自己缩放淡入。
        Spacer(Modifier.width(10.dp))
        PinCheckIcon(selected = selected)
    }
}
