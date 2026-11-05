<script setup>
import { ref } from 'vue'
import zhCN from 'ant-design-vue/es/locale/zh_CN';
import dayjs from 'dayjs';
import 'dayjs/locale/zh-cn';


// 设置时间类组件为中文
dayjs.locale('zh-cn');

// 设置 Ant Design Vue 组件库默认语言为中文
const locale = ref(zhCN)

</script>

<template>
  <a-config-provider :locale="locale">
      <!-- <div>
        <h1 class="text-3xl font-bold bg-yellow-500">
          犬小哈实战专栏!
        </h1>
        <a-button type="primary">开始学习</a-button>
      </div> -->
      <!-- 动态渲染组件 -->
      <router-view></router-view>
  </a-config-provider>
</template>

<style scoped>

</style>
