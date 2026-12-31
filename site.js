'use strict'
const $ = selector => document.querySelector(selector)
const all = selector => Array.from(document.querySelectorAll(selector))
const examples = [
  {
    file:'《贪心算法》', avatar:'logo.svg', asset:'lecture.png', cite:'讲义第 25 页',
    title:'Greedy Algorithms · PDF 第 25 页',
    caption:'讲义的 PDF 第 25 页对应幻灯片页脚 24。上半页的贪心选择性质给出了选择最早结束活动的依据。',
    questions:[
      ['为什么非要先选最早结束的活动？','先结束，给后面留的时间就更多。',
       '拿任意一个最优安排，把第一场换成最早结束的活动。它结束得只会更早或一样早，后面安排好的活动仍然都能参加，所以总场数不会减少。',
       '把最优安排的第一场换成最早结束的活动，为什么不影响最优性？',
       '替换后结束时间不会推迟，后续活动仍然可选，总场数不变。'],
      ['那我每次选时间最短的，行不行？','最短的活动也可能卡在两场中间。',
       '假设三场活动的时间分别是 8–11 点、10–12 点和 11–14 点。最短的是中间那场，选它就只能参加一场。先选 11 点结束的那场，还能接着参加第三场。',
       '活动选择问题里，“最短”和“最早结束”有什么区别？',
       '最短只看持续时间，可能挡住前后两场。最早结束能给后面的活动留下最多时间。']
    ]
  },
  {
    file:'《World Models》', avatar:'scholar.webp', asset:'world.webp', cite:'论文图 4',
    title:'World Models · 第 2 页 · 图 4',
    caption:'Ha 与 Schmidhuber，World Models（2018）。图 4 中，横向箭头连接相邻时刻的记忆模块 M。可滚动查看整页。',
    questions:[
      ['只看一帧，能知道车往哪儿开吗？','同一个位置，车可能朝不同方向运动。',
       '单帧告诉我们车在哪里，却未必能说明它刚从哪里来。看图 4，横向箭头把前一时刻的记忆传给下一时刻。控制器同时参考当前画面和这段记忆，再决定怎么开。',
       '为什么控制器需要当前画面以外的信息？','相同画面可能对应不同的运动状态。记忆提供历史信息，帮助控制器区分这些情况。'],
      ['图里的 V、M、C 各自管什么？','V 看画面，M 记变化，C 选动作。',
       '沿着图 4 里的一列看，V 把一帧画面压缩成特征，M 根据过往信息和动作更新记忆。C 把当前的视觉特征和记忆放在一起，决定下一步动作。',
       '图 4 里，控制器 C 的两类输入是什么？','视觉模块 V 输出的当前画面特征，以及记忆模块 M 保留的历史状态。']
    ]
  }
]
let mode, selection
const active = () => examples[mode]
const example = () => active().questions[selection]
function showQuestion(i) {
  selection=i
  all('#questions button').forEach((b,j)=>b.setAttribute('aria-pressed',i===j))
  $('#summary').textContent=example()[1]
  $('#reply').textContent=example()[2]
}
function setMode(i) {
  if(mode===i) return
  mode=i
  const data=active()
  all('[data-mode]').forEach((b,j)=>b.setAttribute('aria-pressed',i===j))
  $('#avatar').src='assets/'+data.avatar
  $('#file').textContent=data.file
  $('#cite span').textContent=data.cite
  $('#questions').replaceChildren(...data.questions.map(([text],j)=>{
    const b=document.createElement('button')
    b.innerHTML='<svg aria-hidden="true"><use href="#next"/></svg>'
    b.prepend(text)
    b.addEventListener('click',()=>showQuestion(j))
    return b
  }))
  showQuestion(0)
}
all('[data-mode]').forEach((b,i)=>b.addEventListener('click',()=>setMode(i)))
setMode(0)

all('dialog').forEach(d=>{
  d.querySelector('.close').onclick=()=>d.close()
  d.addEventListener('click',e=>{
    const r=d.getBoundingClientRect()
    if(e.target===d && (e.clientX<r.left||e.clientX>r.right||e.clientY<r.top||e.clientY>r.bottom))d.close()
  })
})
const paper=$('#original'), pageBox=$('.paper-view'), zoom=$('#zoom')
function positionPaper(detail){
  paper.classList.toggle('detail',detail)
  zoom.textContent=detail?'查看整页':'放大原文'
  zoom.setAttribute('aria-pressed',detail)
  pageBox.scrollTop=mode===1 && detail ? paper.height*.66-pageBox.clientHeight/2 : 0
  pageBox.scrollLeft=mode===1 && detail ? paper.width*.71-pageBox.clientWidth/2 : 0
}
zoom.onclick=()=>positionPaper(!paper.classList.contains('detail'))
$('#cite').onclick=()=>{
  const data=active(), image=paper
  image.classList.toggle('paper',mode===1)
  image.alt=data.title
  $('#source-title').textContent=data.title
  $('#caption').textContent=data.caption
  image.onload=()=>positionPaper(mode===1)
  $('#source').showModal()
  image.src='assets/'+data.asset
}
function turnCard(back) {
  $('#turn').classList.toggle('back',back)
  $('#side').textContent=back?'答案':'问题'
  $('#card-copy').textContent=example()[back?4:3]
  $('#instruction').textContent=back?'再试一次':'翻开看答案'
  if(!matchMedia('(prefers-reduced-motion: reduce)').matches)
    $('#turn').animate([{transform:'perspective(700px) rotateX(-32deg)',opacity:.6},{transform:'none',opacity:1}],{duration:220,easing:'ease-out'})
}
$('#card').onclick=()=>{$('#study').showModal();turnCard(false)}
$('#turn').onclick=()=>turnCard(!$('#turn').classList.contains('back'))

const player=$('#video'), chapters=all('#chapters button')
let seekTarget=null
function highlight(time){
  const chapter=chapters.filter(c=>Number(c.dataset.time)<=time+.02).pop()
  for(const c of chapters) {
    if(c===chapter)c.setAttribute('aria-current','true')
    else c.removeAttribute('aria-current')
  }
}
function playbackError(){
  $('#playback').textContent='暂时无法在线播放，请重试或点击上方的下载链接。'
}
function playAt(time){
  $('#playback').textContent=''
  if(typeof time==='number'){
    if(player.readyState>0) player.currentTime=time
    else seekTarget=time
    highlight(time)
  }
  player.play().catch(e=>{if(e.name!=='AbortError')playbackError()})
}
player.onloadedmetadata=()=>{
  if(seekTarget!==null){player.currentTime=seekTarget;seekTarget=null}
}
player.ontimeupdate=()=>highlight(player.currentTime)
player.onplay=()=>{$('#start').hidden=true}
player.onended=()=>{$('#start').hidden=false}
player.onerror=playbackError
$('#start').onclick=()=>playAt()
$('#watch').onclick=()=>playAt()
chapters.forEach(b=>b.onclick=()=>{
  playAt(Number(b.dataset.time))
  const r=player.getBoundingClientRect()
  if(r.top<$('header').offsetHeight||r.bottom>innerHeight) player.scrollIntoView({block:'start'})
})
highlight(0)

const navigation=all('nav a')
function followScroll(){
  const offset=$('header').offsetHeight+Math.min(180,innerHeight*.25)
  let current=navigation.filter(a=>$(a.hash).getBoundingClientRect().top<=offset).pop()
  if(innerHeight+scrollY>document.documentElement.scrollHeight-4) current=navigation.at(-1)
  navigation.forEach(a=>{
    if(a===current)a.setAttribute('aria-current','location')
    else a.removeAttribute('aria-current')
  })
}
window.addEventListener('scroll',followScroll,{passive:true})
window.addEventListener('resize',followScroll)
followScroll()
