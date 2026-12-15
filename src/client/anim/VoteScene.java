package client.anim;

/*
 * 투표 장면. 고르는 건 아래 띠의 사진 카드에서 하고(12/16 예린 선택 시안 B),
 * 테이블에서는 내가 고른 사람 표정만 당황(땀방울)으로 바꿔 화면을 깔끔하게 둔다.
 */
public final class VoteScene extends TableScene {
    private String target = "";

    public VoteScene(String players, String me) { super(players, me); }

    public void select(String nickname) { target = nickname; }

    @Override protected CharacterArt.Face face(String name) {
        return name.equals(target) ? CharacterArt.Face.POINTED : CharacterArt.Face.NORMAL;
    }
}
