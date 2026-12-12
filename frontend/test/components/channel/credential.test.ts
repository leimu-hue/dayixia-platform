import { describe, expect, it } from 'vitest'

import type { ChannelTypeDescriptor } from '@/api/types/channel'
import { collectChannelCredential } from '@/components/channel/credential'

const qqDescriptor: ChannelTypeDescriptor = {
  type: 'QQ',
  displayName: 'QQ 机器人',
  builtIn: false,
  manageable: true,
  credentialRequired: true,
  accountKeyPattern: '^[A-Za-z0-9_.:-]{1,128}$',
  credentialFields: [
    { key: 'appId', label: 'App ID', required: true, maxLength: 128 },
    { key: 'appSecret', label: 'App Secret', required: true, maxLength: 2048 },
    { key: 'token', label: 'Token', required: false, maxLength: 2048 },
  ],
}

const optionalDescriptor: ChannelTypeDescriptor = {
  ...qqDescriptor,
  credentialRequired: false,
  credentialFields: [{ key: 'token', label: 'Token', required: false, maxLength: 2048 }],
}

const noCredentialDescriptor: ChannelTypeDescriptor = {
  ...qqDescriptor,
  credentialRequired: false,
  credentialFields: [],
}

describe('collectChannelCredential', () => {
  it('新建时全部留空且类型要求凭证 → 报错', () => {
    expect(collectChannelCredential({}, qqDescriptor, false)).toEqual({
      error: '请填写凭证字段',
    })
  })

  it('新建时只填可选字段而缺必填字段 → 报出缺失字段', () => {
    expect(collectChannelCredential({ token: 'abc' }, qqDescriptor, false)).toEqual({
      error: '请填写凭证字段：App ID、App Secret',
    })
  })

  it('新建时补齐必填字段 → 返回凭证对象', () => {
    expect(
      collectChannelCredential({ appId: '102', appSecret: 'secret' }, qqDescriptor, false),
    ).toEqual({ credential: { appId: '102', appSecret: 'secret' } })
  })

  it('编辑时全部留空 → 省略凭证，表示保持原凭证', () => {
    expect(collectChannelCredential({ appId: '   ' }, qqDescriptor, true)).toEqual({})
  })

  it('编辑时填写任意字段 → 仍要求补齐必填字段', () => {
    expect(collectChannelCredential({ appId: '102' }, qqDescriptor, true)).toEqual({
      error: '请填写凭证字段：App Secret',
    })
  })

  it('类型不要求凭证时全部留空 → 不配置', () => {
    expect(collectChannelCredential(undefined, optionalDescriptor, false)).toEqual({})
  })

  it('类型无凭证字段时直接返回空结果', () => {
    expect(collectChannelCredential({ anything: 'x' }, noCredentialDescriptor, false)).toEqual({})
  })
})
